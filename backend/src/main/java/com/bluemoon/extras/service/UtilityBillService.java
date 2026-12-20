package com.bluemoon.extras.service;

import com.bluemoon.extras.dto.ExtrasDtos.*;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Điện, nước, internet thu hộ nhà cung cấp: ban quản lý nhập số tiền mỗi hộ phải trả tháng này (theo thông báo
 * của nhà cung cấp). Mỗi số tiền thành một dòng fee_collections nên được thu bằng luồng thu tiền bình thường.
 */
@Service
public class UtilityBillService {

    private final HouseholdRepository householdRepository;
    private final FeeCollectionRepository collectionRepository;
    private final ExtraFeeItemProvider feeItems;

    public UtilityBillService(
            HouseholdRepository householdRepository,
            FeeCollectionRepository collectionRepository,
            ExtraFeeItemProvider feeItems) {
        this.householdRepository = householdRepository;
        this.collectionRepository = collectionRepository;
        this.feeItems = feeItems;
    }

    /** Bảng nhập: mọi hộ, kèm số tiền đã nhập cho dịch vụ và tháng này (nếu có). */
    @Transactional(readOnly = true)
    public List<UtilityRow> list(String utilityType, String billingCycle) {
        String type = ExtraFeeRules.utilityType(utilityType);
        String cycle = ExtraFeeRules.billingCycle(billingCycle);

        FeeItem fee = feeItems.find(type, cycle);
        Map<Long, FeeCollection> byHousehold = fee == null ? Map.of() : collectionsByHousehold(fee);

        return householdRepository.search(null).stream().map(h -> {
            FeeCollection c = byHousehold.get(h.getId());
            return new UtilityRow(
                    h.getId(),
                    h.getApartment().getRoomCode(),
                    h.getApartment().getFloorNumber(),
                    h.getHeadOfHousehold(),
                    c == null ? null : c.getId(),
                    c == null ? null : c.getAmountDue(),
                    c == null ? null : c.getAmountPaid(),
                    c == null ? null : c.getStatus());
        }).toList();
    }

    /**
     * Lưu số tiền đã nhập. Ô trống hoặc bằng 0 nghĩa là hộ không có khoản này trong tháng:
     * khoản chưa nộp đã lưu trước đó bị xóa, khoản đã có tiền nộp thì giữ lại và báo cảnh báo.
     */
    @Transactional
    public UtilitySaveResult save(UtilitySaveRequest req, String username) {
        String type = ExtraFeeRules.utilityType(req.utilityType());
        String cycle = ExtraFeeRules.billingCycle(req.billingCycle());

        // Tách dòng có số tiền và dòng để trống; một hộ xuất hiện hai lần thì báo lỗi.
        Map<Long, BigDecimal> amounts = new LinkedHashMap<>();
        Set<Long> cleared = new LinkedHashSet<>();
        for (UtilityEntry e : req.entries()) {
            boolean blank = e.amount() == null || e.amount().signum() <= 0;
            if (amounts.containsKey(e.householdId()) || cleared.contains(e.householdId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Hộ " + e.householdId() + " bị nhập trùng");
            }
            if (blank) {
                cleared.add(e.householdId());
            } else {
                amounts.put(e.householdId(), e.amount());
            }
        }

        // Toàn bộ để trống chỉ hợp lệ khi tháng này đã có khoản thu (để xóa các khoản chưa nộp).
        FeeItem existingFee = amounts.isEmpty() ? feeItems.find(type, cycle) : null;
        if (amounts.isEmpty() && existingFee == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nhập ít nhất một số tiền lớn hơn 0");
        }

        Map<Long, Household> households = householdRepository.search(null).stream()
                .collect(Collectors.toMap(Household::getId, Function.identity()));
        for (Long id : amounts.keySet()) {
            if (!households.containsKey(id)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hộ: " + id);
            }
        }

        FeeItem fee = existingFee;
        if (fee == null) {
            String name = ExtraFeeRules.utilityLabel(type) + " " + ExtraFeeRules.monthLabel(cycle);
            fee = feeItems.findOrCreate(
                    type, ExtraFeeRules.BILLING_MANUAL, name,
                    "BQT thu hộ theo thông báo của nhà cung cấp", cycle, req.dueDate(), username);
        }
        Map<Long, FeeCollection> existing = collectionsByHousehold(fee);

        List<FeeCollection> toSave = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        int created = 0, updated = 0, unchanged = 0;
        for (Map.Entry<Long, BigDecimal> entry : amounts.entrySet()) {
            Household h = households.get(entry.getKey());
            BigDecimal amount = entry.getValue();
            FeeCollection c = existing.get(h.getId());
            if (c == null) {
                c = new FeeCollection();
                c.setFeeItem(fee);
                c.setHousehold(h);
                c.setAmountDue(amount);
                c.setAmountPaid(BigDecimal.ZERO);
                c.setStatus("UNPAID");
                toSave.add(c);
                created++;
            } else if (c.getAmountDue().compareTo(amount) == 0) {
                unchanged++;
            } else if (c.getAmountPaid().signum() > 0) {
                warnings.add(h.getApartment().getRoomCode() + ": đã có thanh toán nên không đổi được số tiền");
            } else {
                c.setAmountDue(amount);
                toSave.add(c);
                updated++;
            }
        }

        List<FeeCollection> toRemove = new ArrayList<>();
        for (Long id : cleared) {
            FeeCollection c = existing.get(id);
            if (c == null) {
                continue;
            }
            if (c.getAmountPaid().signum() > 0) {
                warnings.add(c.getHousehold().getApartment().getRoomCode()
                        + ": đã có thanh toán nên không xóa được khoản này");
            } else {
                toRemove.add(c);
            }
        }

        collectionRepository.saveAll(toSave);
        if (!toRemove.isEmpty()) {
            collectionRepository.deleteAll(toRemove);
        }
        return new UtilitySaveResult(
                fee.getId(), fee.getName(), created, updated, unchanged, toRemove.size(), warnings);
    }

    /** Xóa hóa đơn tháng này của một dịch vụ cho mọi hộ; không cho xóa nếu đã có hộ nộp. */
    @Transactional
    public DeleteFeeResult delete(String utilityType, String billingCycle) {
        return feeItems.removeIfUnpaid(ExtraFeeRules.utilityType(utilityType), ExtraFeeRules.billingCycle(billingCycle));
    }

    private Map<Long, FeeCollection> collectionsByHousehold(FeeItem fee) {
        Map<Long, FeeCollection> map = new HashMap<>();
        for (FeeCollection c : collectionRepository.search(fee.getId(), null, null, null)) {
            map.put(c.getHousehold().getId(), c);
        }
        return map;
    }
}
