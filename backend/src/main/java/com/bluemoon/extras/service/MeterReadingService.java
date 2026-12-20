package com.bluemoon.extras.service;

import com.bluemoon.extras.dto.ExtrasDtos.*;
import com.bluemoon.extras.entity.MeterReading;
import com.bluemoon.extras.entity.UtilitySetting;
import com.bluemoon.extras.entity.UtilityTariff;
import com.bluemoon.extras.repository.MeterReadingRepository;
import com.bluemoon.extras.repository.UtilitySettingRepository;
import com.bluemoon.extras.repository.UtilityTariffRepository;
import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.repository.HouseholdRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Tiền điện, nước tính theo chỉ số công tơ: ban quản lý nhập chỉ số mới của từng hộ, hệ thống lấy
 * chỉ số cũ từ tháng trước, tính tiền theo bảng giá bậc thang (các bậc, rồi VAT và phí môi trường)
 * và tạo khoản thu cho hộ. Internet không có công tơ nên vẫn nhập số tiền (xem {@link UtilityBillService}).
 */
@Service
public class MeterReadingService {

    private static final Set<String> METERED = Set.of(ExtraFeeRules.ELECTRICITY, ExtraFeeRules.WATER);

    private final MeterReadingRepository readingRepository;
    private final UtilityTariffRepository tariffRepository;
    private final UtilitySettingRepository settingRepository;
    private final HouseholdRepository householdRepository;
    private final FeeCollectionRepository collectionRepository;
    private final ExtraFeeItemProvider feeItems;
    private final UtilityBillService utilityBillService;

    public MeterReadingService(
            MeterReadingRepository readingRepository,
            UtilityTariffRepository tariffRepository,
            UtilitySettingRepository settingRepository,
            HouseholdRepository householdRepository,
            FeeCollectionRepository collectionRepository,
            ExtraFeeItemProvider feeItems,
            UtilityBillService utilityBillService) {
        this.readingRepository = readingRepository;
        this.tariffRepository = tariffRepository;
        this.settingRepository = settingRepository;
        this.householdRepository = householdRepository;
        this.collectionRepository = collectionRepository;
        this.feeItems = feeItems;
        this.utilityBillService = utilityBillService;
    }

    /** Bảng giá đang áp dụng cho điện hoặc nước. */
    @Transactional(readOnly = true)
    public TariffView tariff(String utilityType) {
        String type = meteredType(utilityType);
        UtilitySetting setting = settingRepository.findById(type).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Chưa có biểu giá cho loại này"));
        List<TariffTier> tiers = tariffRepository.findByUtilityTypeOrderByTierNo(type).stream()
                .map(t -> new TariffTier(t.getTierNo(), t.getFromQty(), t.getToQty(), t.getUnitPrice()))
                .toList();
        if (tiers.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Chưa có biểu giá cho loại này");
        }
        return new TariffView(type, setting.getUnit(), setting.getVatPercent(), setting.getEnvFeePercent(),
                setting.getNote(), tiers);
    }

    /** Bảng chốt của một tháng: mọi hộ, chỉ số cũ lấy từ tháng trước. */
    @Transactional(readOnly = true)
    public List<MeterRow> list(String utilityType, String billingCycle) {
        String type = meteredType(utilityType);
        String cycle = ExtraFeeRules.billingCycle(billingCycle);

        Map<Long, MeterReading> thisMonth = byHousehold(readingRepository.findByUtilityTypeAndBillingCycle(type, cycle));
        Map<Long, MeterReading> before = lastReadingBefore(type, cycle);
        Set<Long> later = householdsWithLaterReading(type, cycle);
        FeeItem fee = feeItems.find(type, cycle);
        Map<Long, FeeCollection> collections = fee == null ? Map.of() : collectionsByHousehold(fee);

        return householdRepository.search(null).stream().map(h -> {
            MeterReading now = thisMonth.get(h.getId());
            MeterReading last = before.get(h.getId());
            FeeCollection c = collections.get(h.getId());
            BigDecimal previous = now != null ? now.getPreviousIndex() : last == null ? null : last.getCurrentIndex();
            return new MeterRow(
                    h.getId(),
                    h.getApartment().getRoomCode(),
                    h.getApartment().getFloorNumber(),
                    h.getHeadOfHousehold(),
                    previous,
                    last == null, // chỉ lần chốt đầu tiên mới phải nhập chỉ số ban đầu
                    now == null ? null : now.getCurrentIndex(),
                    now == null ? null : now.getConsumption(),
                    now == null ? null : now.getAmount(),
                    c == null ? null : c.getId(),
                    c == null ? null : c.getAmountPaid(),
                    c == null ? null : c.getStatus(),
                    later.contains(h.getId()));
        }).toList();
    }

    /**
     * Lưu chỉ số vừa nhập và tạo/cập nhật khoản thu của các hộ. Hộ đã nộp tiền giữ nguyên chỉ số và hóa đơn
     * (báo lại dưới dạng cảnh báo); các hộ còn lại lưu cả hoặc không: một chỉ số sai là cả yêu cầu bị từ chối.
     */
    @Transactional
    public UtilitySaveResult save(MeterSaveRequest req, String username) {
        String type = meteredType(req.utilityType());
        String cycle = ExtraFeeRules.billingCycle(req.billingCycle());
        TariffView tariff = tariff(type);
        List<TieredPricing.Tier> tiers = tariff.tiers().stream()
                .map(t -> new TieredPricing.Tier(t.fromQty(), t.toQty(), t.unitPrice()))
                .toList();

        Map<Long, MeterEntry> entries = new LinkedHashMap<>();
        for (MeterEntry e : req.entries()) {
            if (e.currentIndex() == null) {
                continue; // hộ này không nhập gì
            }
            if (entries.put(e.householdId(), e) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Một hộ xuất hiện hai lần trong danh sách");
            }
        }
        if (entries.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hãy nhập chỉ số mới cho ít nhất một hộ");
        }

        Map<Long, Household> households = householdRepository.search(null).stream()
                .collect(Collectors.toMap(Household::getId, h -> h));
        Map<Long, MeterReading> thisMonth = byHousehold(readingRepository.findByUtilityTypeAndBillingCycle(type, cycle));
        Map<Long, MeterReading> before = lastReadingBefore(type, cycle);
        Set<Long> later = householdsWithLaterReading(type, cycle);
        FeeItem fee = feeItems.find(type, cycle);
        Map<Long, FeeCollection> collections = fee == null ? Map.of() : collectionsByHousehold(fee);

        List<String> warnings = new ArrayList<>();
        List<MeterReading> readings = new ArrayList<>();
        List<UtilityEntry> bills = new ArrayList<>();
        List<FeeCollection> toRemove = new ArrayList<>();

        for (MeterEntry e : entries.values()) {
            Household h = households.get(e.householdId());
            if (h == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hộ gia đình " + e.householdId());
            }
            String room = h.getApartment().getRoomCode();
            FeeCollection collection = collections.get(h.getId());
            if (collection != null && collection.getAmountPaid().signum() > 0) {
                warnings.add(room + ": đã có thanh toán nên không đổi được chỉ số");
                continue;
            }
            if (later.contains(h.getId())) {
                // Tháng sau đã tính từ chỉ số này; sửa nó thì hóa đơn tháng sau sẽ sai.
                warnings.add(room + ": tháng sau đã có chỉ số nên không đổi được chỉ số tháng này");
                continue;
            }

            MeterReading last = before.get(h.getId());
            BigDecimal previous = last != null ? last.getCurrentIndex() : e.previousIndex();
            if (previous == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        room + ": chưa có chỉ số cũ, hãy nhập chỉ số đầu kỳ");
            }
            if (e.currentIndex().compareTo(previous) < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        room + ": chỉ số mới nhỏ hơn chỉ số cũ (" + previous.stripTrailingZeros().toPlainString() + ")");
            }

            BigDecimal consumption = e.currentIndex().subtract(previous);
            TieredPricing.Bill bill = TieredPricing.price(tiers, consumption, tariff.vatPercent(), tariff.envFeePercent());

            MeterReading r = thisMonth.getOrDefault(h.getId(), new MeterReading());
            r.setHouseholdId(h.getId());
            r.setUtilityType(type);
            r.setBillingCycle(cycle);
            r.setPreviousIndex(previous);
            r.setCurrentIndex(e.currentIndex());
            r.setConsumption(consumption);
            r.setAmount(bill.total());
            readings.add(r);

            if (bill.total().signum() > 0) {
                bills.add(new UtilityEntry(h.getId(), bill.total()));
            } else if (collection != null) {
                toRemove.add(collection); // lượng dùng về 0, không còn gì để thu
            }
        }

        readingRepository.saveAll(readings);
        if (!toRemove.isEmpty()) {
            collectionRepository.deleteAll(toRemove);
        }
        if (bills.isEmpty()) {
            return new UtilitySaveResult(fee == null ? null : fee.getId(), fee == null ? null : fee.getName(),
                    0, 0, 0, toRemove.size(), warnings);
        }

        UtilitySaveResult saved = utilityBillService.save(
                new UtilitySaveRequest(type, cycle, req.dueDate(), bills), username);
        List<String> allWarnings = new ArrayList<>(warnings);
        allWarnings.addAll(saved.warnings());
        return new UtilitySaveResult(saved.feeItemId(), saved.feeItemName(),
                saved.created(), saved.updated(), saved.unchanged(), toRemove.size() + saved.removed(), allWarnings);
    }

    /**
     * Xóa hóa đơn một tháng của một dịch vụ, với điện/nước thì xóa cả chỉ số tháng đó, trong cùng một transaction.
     * Không cho xóa khi tháng sau đang tính tiếp từ các chỉ số này.
     */
    @Transactional
    public DeleteFeeResult deleteBills(String utilityType, String billingCycle) {
        String type = ExtraFeeRules.utilityType(utilityType);
        String cycle = ExtraFeeRules.billingCycle(billingCycle);
        if (METERED.contains(type)) {
            Set<Long> thisMonth = byHousehold(readingRepository.findByUtilityTypeAndBillingCycle(type, cycle)).keySet();
            boolean continued = householdsWithLaterReading(type, cycle).stream().anyMatch(thisMonth::contains);
            if (continued) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Không thể xóa: tháng sau đã có chỉ số nối tiếp tháng này. Hãy xóa tháng mới nhất trước.");
            }
        }
        DeleteFeeResult result = utilityBillService.delete(type, cycle);
        clearIfMetered(type, cycle);
        return result;
    }

    /** Gọi sau khi xóa hóa đơn của tháng, để chỉ số tháng đó không còn bị lấy làm "chỉ số tháng trước". */
    @Transactional
    public void clearIfMetered(String utilityType, String billingCycle) {
        String type = ExtraFeeRules.utilityType(utilityType);
        if (METERED.contains(type)) {
            readingRepository.deleteByUtilityTypeAndBillingCycle(type, ExtraFeeRules.billingCycle(billingCycle));
        }
    }

    private String meteredType(String raw) {
        String type = ExtraFeeRules.utilityType(raw);
        if (!METERED.contains(type)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Loại này không tính theo chỉ số, hãy nhập số tiền trực tiếp");
        }
        return type;
    }

    /**
     * Thay bảng giá điện hoặc nước. Hóa đơn đã lưu giữ nguyên số tiền; giá mới áp dụng từ lần lưu chỉ số tiếp theo.
     */
    @Transactional
    public TariffView updateTariff(TariffUpdateRequest req) {
        String type = meteredType(req.utilityType());
        UtilitySetting setting = settingRepository.findById(type).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Chưa có biểu giá cho loại này"));

        List<TariffTierInput> tiers = req.tiers();
        for (int i = 0; i < tiers.size(); i++) {
            TariffTierInput t = tiers.get(i);
            int no = i + 1;
            boolean last = i == tiers.size() - 1;
            BigDecimal expectedFrom = i == 0 ? BigDecimal.ZERO : tiers.get(i - 1).toQty();
            if (t.fromQty().compareTo(expectedFrom) != 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Bậc " + no + " phải bắt đầu từ " + expectedFrom.stripTrailingZeros().toPlainString());
            }
            if (!last && t.toQty() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ bậc cuối cùng được để trống \"đến\"");
            }
            if (t.toQty() != null && t.toQty().compareTo(t.fromQty()) <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bậc " + no + ": \"đến\" phải lớn hơn \"từ\"");
            }
        }

        setting.setVatPercent(req.vatPercent());
        setting.setEnvFeePercent(req.envFeePercent());
        setting.setNote(req.note() == null || req.note().isBlank() ? null : req.note().trim());
        settingRepository.save(setting);

        // Xóa rồi flush trước: (utility_type, tier_no) là unique, nếu không Hibernate sẽ insert trước khi xóa.
        tariffRepository.deleteAll(tariffRepository.findByUtilityTypeOrderByTierNo(type));
        tariffRepository.flush();
        List<UtilityTariff> rows = new ArrayList<>();
        for (int i = 0; i < tiers.size(); i++) {
            UtilityTariff t = new UtilityTariff();
            t.setUtilityType(type);
            t.setTierNo(i + 1);
            t.setFromQty(tiers.get(i).fromQty());
            t.setToQty(tiers.get(i).toQty());
            t.setUnitPrice(tiers.get(i).unitPrice());
            rows.add(t);
        }
        tariffRepository.saveAll(rows);
        return tariff(type);
    }

    private Set<Long> householdsWithLaterReading(String type, String cycle) {
        Set<Long> ids = new HashSet<>();
        for (MeterReading r : readingRepository.findByUtilityTypeAndBillingCycleGreaterThan(type, cycle)) {
            ids.add(r.getHouseholdId());
        }
        return ids;
    }

    private Map<Long, MeterReading> byHousehold(List<MeterReading> readings) {
        Map<Long, MeterReading> map = new HashMap<>();
        for (MeterReading r : readings) {
            map.put(r.getHouseholdId(), r);
        }
        return map;
    }

    /** Chỉ số gần nhất của mỗi hộ ở các tháng trước {@code cycle}. */
    private Map<Long, MeterReading> lastReadingBefore(String type, String cycle) {
        Map<Long, MeterReading> map = new HashMap<>();
        for (MeterReading r : readingRepository
                .findByUtilityTypeAndBillingCycleLessThanOrderByBillingCycleDesc(type, cycle)) {
            map.putIfAbsent(r.getHouseholdId(), r); // đã sắp mới nhất trước nên lấy bản đầu tiên
        }
        return map;
    }

    private Map<Long, FeeCollection> collectionsByHousehold(FeeItem fee) {
        Map<Long, FeeCollection> map = new HashMap<>();
        for (FeeCollection c : collectionRepository.search(fee.getId(), null, null, null)) {
            map.put(c.getHousehold().getId(), c);
        }
        return map;
    }
}
