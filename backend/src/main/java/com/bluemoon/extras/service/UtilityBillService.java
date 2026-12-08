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
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Electricity, water and internet are collected on behalf of the providers: the board types in what each
 * household owes this month (from the provider's notice). Each amount becomes a fee_collections row, so the
 * ordinary payment flow of the fee module collects it.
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

    /** Entry grid: every household, with the amount already entered for this utility and month (if any). */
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

    /** Save the amounts typed in. Blank or zero amounts are ignored. */
    @Transactional
    public UtilitySaveResult save(UtilitySaveRequest req, String username) {
        String type = ExtraFeeRules.utilityType(req.utilityType());
        String cycle = ExtraFeeRules.billingCycle(req.billingCycle());

        // Keep only the lines with an amount; reject two lines for the same household.
        Map<Long, BigDecimal> amounts = new LinkedHashMap<>();
        for (UtilityEntry e : req.entries()) {
            if (e.amount() == null || e.amount().signum() <= 0) {
                continue;
            }
            if (amounts.put(e.householdId(), e.amount()) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Household " + e.householdId() + " appears more than once");
            }
        }
        if (amounts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter at least one amount greater than zero");
        }

        Map<Long, Household> households = householdRepository.search(null).stream()
                .collect(Collectors.toMap(Household::getId, Function.identity()));
        for (Long id : amounts.keySet()) {
            if (!households.containsKey(id)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Household not found: " + id);
            }
        }

        String name = ExtraFeeRules.utilityLabel(type) + " " + ExtraFeeRules.monthLabel(cycle);
        FeeItem fee = feeItems.findOrCreate(
                type, ExtraFeeRules.BILLING_MANUAL, name,
                "BQT thu hộ theo thông báo của nhà cung cấp", cycle, req.dueDate(), username);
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
        collectionRepository.saveAll(toSave);
        return new UtilitySaveResult(fee.getId(), fee.getName(), created, updated, unchanged, warnings);
    }

    /** Remove this month's bill of one utility for every household; refused if anyone has paid. */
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
