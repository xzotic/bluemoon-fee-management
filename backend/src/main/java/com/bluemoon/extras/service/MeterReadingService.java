package com.bluemoon.extras.service;

import com.bluemoon.extras.dto.ExtrasDtos.*;
import com.bluemoon.extras.entity.MeterReading;
import com.bluemoon.extras.entity.UtilitySetting;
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
 * Electricity and water are billed from meter readings: the office types the new index of every
 * household, the system takes the old index from the previous month, prices the consumption with the
 * progressive price list (tiers, then VAT and environment fee) and creates the household's collection.
 * Internet has no meter, so it stays a typed amount (see {@link UtilityBillService}).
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

    /** The price list in force for one metered utility. */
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

    /** The sheet for one month: every household with the old index filled in from last month. */
    @Transactional(readOnly = true)
    public List<MeterRow> list(String utilityType, String billingCycle) {
        String type = meteredType(utilityType);
        String cycle = ExtraFeeRules.billingCycle(billingCycle);

        Map<Long, MeterReading> thisMonth = byHousehold(readingRepository.findByUtilityTypeAndBillingCycle(type, cycle));
        Map<Long, MeterReading> before = lastReadingBefore(type, cycle);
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
                    last == null, // only a household's first reading needs the starting index typed in
                    now == null ? null : now.getCurrentIndex(),
                    now == null ? null : now.getConsumption(),
                    now == null ? null : now.getAmount(),
                    c == null ? null : c.getId(),
                    c == null ? null : c.getAmountPaid(),
                    c == null ? null : c.getStatus());
        }).toList();
    }

    /**
     * Saves the readings typed in and creates or updates the households' collections. A household that
     * already paid keeps its reading and bill (reported as a warning); the others are all or nothing:
     * one bad index rejects the whole request and nothing is saved.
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
                continue; // nothing typed for this household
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
                toRemove.add(collection); // consumption became zero: there is nothing left to collect
            }
        }

        readingRepository.saveAll(readings);
        if (!toRemove.isEmpty()) {
            collectionRepository.deleteAll(toRemove);
        }
        if (bills.isEmpty()) {
            return new UtilitySaveResult(fee == null ? null : fee.getId(), fee == null ? null : fee.getName(),
                    0, 0, 0, warnings);
        }

        UtilitySaveResult saved = utilityBillService.save(
                new UtilitySaveRequest(type, cycle, req.dueDate(), bills), username);
        List<String> allWarnings = new ArrayList<>(warnings);
        allWarnings.addAll(saved.warnings());
        return new UtilitySaveResult(saved.feeItemId(), saved.feeItemName(),
                saved.created(), saved.updated(), saved.unchanged(), allWarnings);
    }

    /** Called after a month's bills were deleted, so its readings do not linger as "last month's index". */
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

    private Map<Long, MeterReading> byHousehold(List<MeterReading> readings) {
        Map<Long, MeterReading> map = new HashMap<>();
        for (MeterReading r : readings) {
            map.put(r.getHouseholdId(), r);
        }
        return map;
    }

    /** Each household's latest reading from a month earlier than {@code cycle}. */
    private Map<Long, MeterReading> lastReadingBefore(String type, String cycle) {
        Map<Long, MeterReading> map = new HashMap<>();
        for (MeterReading r : readingRepository
                .findByUtilityTypeAndBillingCycleLessThanOrderByBillingCycleDesc(type, cycle)) {
            map.putIfAbsent(r.getHouseholdId(), r); // newest first, so the first one wins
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
