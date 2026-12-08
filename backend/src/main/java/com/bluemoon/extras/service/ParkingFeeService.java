package com.bluemoon.extras.service;

import com.bluemoon.extras.dto.ExtrasDtos.*;
import com.bluemoon.extras.entity.Vehicle;
import com.bluemoon.extras.repository.VehicleRepository;
import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import com.bluemoon.resident.entity.Household;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Parking fee: per household, 70,000 per motorbike + 1,200,000 per car, one fee item per month. */
@Service
public class ParkingFeeService {

    private final VehicleRepository vehicleRepository;
    private final FeeCollectionRepository collectionRepository;
    private final ExtraFeeItemProvider feeItems;

    public ParkingFeeService(
            VehicleRepository vehicleRepository,
            FeeCollectionRepository collectionRepository,
            ExtraFeeItemProvider feeItems) {
        this.vehicleRepository = vehicleRepository;
        this.collectionRepository = collectionRepository;
        this.feeItems = feeItems;
    }

    /** Remove this month's parking fee for every household; refused if anyone has paid. */
    @Transactional
    public DeleteFeeResult delete(String billingCycle) {
        return feeItems.removeIfUnpaid(ExtraFeeRules.PARKING, ExtraFeeRules.billingCycle(billingCycle));
    }

    /** What every household would be charged right now (nothing is saved). */
    @Transactional(readOnly = true)
    public ParkingPreview preview() {
        List<ParkingPreviewRow> rows = tally().values().stream()
                .map(t -> new ParkingPreviewRow(
                        t.household.getId(),
                        t.household.getApartment().getRoomCode(),
                        t.household.getHeadOfHousehold(),
                        t.motorbikes, t.cars, t.amount()))
                .toList();
        BigDecimal total = rows.stream().map(ParkingPreviewRow::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ParkingPreview(rows, total);
    }

    /**
     * Create (or refresh) the month's parking fee item and one collection per household that has vehicles.
     * Running it again is safe: unpaid collections get the new total, collections with payments are left alone.
     */
    @Transactional
    public ParkingGenerateResult generate(ParkingGenerateRequest req, String username) {
        String cycle = ExtraFeeRules.billingCycle(req.billingCycle());
        Map<Long, Tally> tally = tally();
        if (tally.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No vehicles are registered yet");
        }

        String name = "Phí gửi xe " + ExtraFeeRules.monthLabel(cycle);
        FeeItem fee = feeItems.findOrCreate(
                ExtraFeeRules.PARKING, ExtraFeeRules.BILLING_PER_VEHICLE, name,
                "Xe máy 70.000đ/xe/tháng, ô tô 1.200.000đ/xe/tháng", cycle, req.dueDate(), username);

        Map<Long, FeeCollection> existing = collectionRepository.search(fee.getId(), null, null, null).stream()
                .collect(Collectors.toMap(c -> c.getHousehold().getId(), Function.identity()));

        List<FeeCollection> toSave = new ArrayList<>();
        int created = 0, updated = 0, unchanged = 0, skipped = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (Tally t : tally.values()) {
            BigDecimal amount = t.amount();
            totalAmount = totalAmount.add(amount);
            FeeCollection c = existing.get(t.household.getId());
            if (c == null) {
                c = new FeeCollection();
                c.setFeeItem(fee);
                c.setHousehold(t.household);
                c.setAmountDue(amount);
                c.setAmountPaid(BigDecimal.ZERO);
                c.setStatus("UNPAID");
                toSave.add(c);
                created++;
            } else if (c.getAmountDue().compareTo(amount) == 0) {
                unchanged++;
            } else if (c.getAmountPaid().signum() > 0) {
                skipped++; // money was already collected, the amount must not change under it
            } else {
                c.setAmountDue(amount);
                toSave.add(c);
                updated++;
            }
        }
        collectionRepository.saveAll(toSave);
        return new ParkingGenerateResult(fee.getId(), fee.getName(), created, updated, unchanged, skipped, totalAmount);
    }

    /** Vehicles grouped by household, keeping the building order (floor, room). */
    private Map<Long, Tally> tally() {
        Map<Long, Tally> byHousehold = new LinkedHashMap<>();
        for (Vehicle v : vehicleRepository.search(null, null, null)) {
            Tally t = byHousehold.computeIfAbsent(v.getHousehold().getId(), id -> new Tally(v.getHousehold()));
            if (ExtraFeeRules.MOTORBIKE.equals(v.getVehicleType())) {
                t.motorbikes++;
            } else if (ExtraFeeRules.CAR.equals(v.getVehicleType())) {
                t.cars++;
            }
        }
        return byHousehold;
    }

    private static final class Tally {
        final Household household;
        int motorbikes;
        int cars;

        Tally(Household household) {
            this.household = household;
        }

        BigDecimal amount() {
            return ExtraFeeRules.MOTORBIKE_FEE.multiply(BigDecimal.valueOf(motorbikes))
                    .add(ExtraFeeRules.CAR_FEE.multiply(BigDecimal.valueOf(cars)));
        }
    }
}
