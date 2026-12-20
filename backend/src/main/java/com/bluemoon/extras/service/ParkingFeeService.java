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

/** Phí gửi xe: mỗi hộ 70.000/xe máy + 1.200.000/ô tô, mỗi tháng một khoản thu. */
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

    /** Xóa phí gửi xe tháng này của mọi hộ; không cho xóa nếu đã có hộ nộp. */
    @Transactional
    public DeleteFeeResult delete(String billingCycle) {
        return feeItems.removeIfUnpaid(ExtraFeeRules.PARKING, ExtraFeeRules.billingCycle(billingCycle));
    }

    /** Số tiền mỗi hộ sẽ phải nộp nếu tạo ngay bây giờ (chỉ xem, không lưu). */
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
     * Tạo (hoặc cập nhật) khoản phí gửi xe của tháng và một khoản cho mỗi hộ có xe.
     * Chạy lại nhiều lần không sao: khoản chưa nộp được tính lại, khoản đã có tiền nộp thì giữ nguyên.
     * Hộ không còn xe nào thì khoản chưa nộp của tháng này bị xóa.
     */
    @Transactional
    public ParkingGenerateResult generate(ParkingGenerateRequest req, String username) {
        String cycle = ExtraFeeRules.billingCycle(req.billingCycle());
        Map<Long, Tally> tally = tally();

        FeeItem fee;
        if (tally.isEmpty()) {
            // Không còn xe nào: chỉ chạy tiếp nếu tháng này đã có khoản thu, để dọn các khoản chưa nộp.
            fee = feeItems.find(ExtraFeeRules.PARKING, cycle);
            if (fee == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chưa có xe nào được đăng ký");
            }
        } else {
            String name = "Phí gửi xe " + ExtraFeeRules.monthLabel(cycle);
            fee = feeItems.findOrCreate(
                    ExtraFeeRules.PARKING, ExtraFeeRules.BILLING_PER_VEHICLE, name,
                    "Xe máy 70.000đ/xe/tháng, ô tô 1.200.000đ/xe/tháng", cycle, req.dueDate(), username);
        }

        Map<Long, FeeCollection> existing = collectionRepository.search(fee.getId(), null, null, null).stream()
                .collect(Collectors.toMap(c -> c.getHousehold().getId(), Function.identity()));

        List<FeeCollection> toSave = new ArrayList<>();
        int created = 0, updated = 0, unchanged = 0, skipped = 0, removed = 0;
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
                skipped++; // đã thu tiền rồi nên không đổi số tiền
            } else {
                c.setAmountDue(amount);
                toSave.add(c);
                updated++;
            }
        }
        // Hộ đã có khoản tháng này nhưng nay không còn xe.
        List<FeeCollection> toRemove = new ArrayList<>();
        for (FeeCollection c : existing.values()) {
            if (tally.containsKey(c.getHousehold().getId())) {
                continue;
            }
            if (c.getAmountPaid().signum() > 0) {
                skipped++; // đã thu tiền rồi nên giữ nguyên
            } else {
                toRemove.add(c);
                removed++;
            }
        }
        collectionRepository.saveAll(toSave);
        if (!toRemove.isEmpty()) {
            collectionRepository.deleteAll(toRemove);
        }
        return new ParkingGenerateResult(
                fee.getId(), fee.getName(), created, updated, unchanged, skipped, removed, totalAmount);
    }

    /** Xe nhóm theo hộ, giữ thứ tự trong tòa nhà (tầng, phòng). */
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
