package com.bluemoon.extras.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class ExtrasDtos {

    // ---------- Xe ----------
    public record VehicleRequest(
            @NotNull Long householdId,
            @NotBlank @Size(max = 20) String vehicleType,
            @NotBlank @Size(max = 20) String licensePlate
    ) {}

    public record VehicleResponse(
            Long id,
            Long householdId,
            String roomCode,
            String headOfHousehold,
            String vehicleType,
            String licensePlate,
            BigDecimal monthlyFee,
            LocalDateTime createdAt
    ) {}

    // ---------- Phí gửi xe ----------
    /** billingCycle dạng "yyyy-MM", giống module khoản thu (vd 2026-11). */
    public record ParkingGenerateRequest(
            @NotBlank @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "phải có dạng 2026-11") String billingCycle,
            LocalDate dueDate
    ) {}

    public record ParkingPreviewRow(
            Long householdId,
            String roomCode,
            String headOfHousehold,
            int motorbikes,
            int cars,
            BigDecimal amount
    ) {}

    public record ParkingPreview(List<ParkingPreviewRow> rows, BigDecimal total) {}

    public record ParkingGenerateResult(
            Long feeItemId,
            String feeItemName,
            int created,
            int updated,
            int unchanged,
            int skippedHasPayments,
            int removed,
            BigDecimal totalAmount
    ) {
        public ParkingGenerateResult(Long feeItemId, String feeItemName, int created, int updated,
                                     int unchanged, int skippedHasPayments, BigDecimal totalAmount) {
            this(feeItemId, feeItemName, created, updated, unchanged, skippedHasPayments, 0, totalAmount);
        }
    }

    // ---------- Điện / nước / internet ----------
    /** Số tiền tháng này của một hộ, lấy từ thông báo của nhà cung cấp. */
    public record UtilityEntry(
            @NotNull Long householdId,
            @DecimalMin("0") @DecimalMax("1000000000") BigDecimal amount
    ) {}

    public record UtilitySaveRequest(
            @NotBlank @Size(max = 30) String utilityType,
            @NotBlank @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "phải có dạng 2026-11") String billingCycle,
            LocalDate dueDate,
            @NotEmpty @Valid List<UtilityEntry> entries
    ) {}

    /** Một dòng trong bảng nhập: mỗi hộ một dòng, kèm số tiền nếu đã nhập. */
    public record UtilityRow(
            Long householdId,
            String roomCode,
            Integer floorNumber,
            String headOfHousehold,
            Long collectionId,
            BigDecimal amountDue,
            BigDecimal amountPaid,
            String status
    ) {}

    public record UtilitySaveResult(
            Long feeItemId,
            String feeItemName,
            int created,
            int updated,
            int unchanged,
            int removed,
            List<String> warnings
    ) {
        public UtilitySaveResult(Long feeItemId, String feeItemName, int created, int updated,
                                 int unchanged, List<String> warnings) {
            this(feeItemId, feeItemName, created, updated, unchanged, 0, warnings);
        }
    }

    /** Kết quả xóa khoản thu của một tháng (gửi xe, điện, ...) cùng các khoản của từng hộ. */
    public record DeleteFeeResult(
            Long feeItemId,
            String feeItemName,
            int removedCollections
    ) {}

    // ---------- Chỉ số công tơ (điện, nước) ----------
    public record TariffTier(int tierNo, BigDecimal fromQty, BigDecimal toQty, BigDecimal unitPrice) {}

    public record TariffView(
            String utilityType,
            String unit,
            BigDecimal vatPercent,
            BigDecimal envFeePercent,
            String note,
            List<TariffTier> tiers
    ) {}

    /** Một hộ trong bảng chốt chỉ số; các trường chỉ số là null khi chưa nhập. */
    public record MeterRow(
            Long householdId,
            String roomCode,
            Integer floorNumber,
            String headOfHousehold,
            BigDecimal previousIndex,
            boolean previousEditable,
            BigDecimal currentIndex,
            BigDecimal consumption,
            BigDecimal amount,
            Long collectionId,
            BigDecimal amountPaid,
            String status,
            /** Tháng sau đã tính tiếp từ chỉ số này nên không sửa được nữa. */
            boolean lockedByLaterMonth
    ) {}

    /** previousIndex chỉ dùng cho lần chốt đầu tiên của hộ; các tháng sau tự lấy chỉ số tháng trước. */
    public record MeterEntry(
            @NotNull Long householdId,
            @DecimalMin("0") BigDecimal previousIndex,
            @DecimalMin("0") BigDecimal currentIndex
    ) {}

    public record MeterSaveRequest(
            @NotBlank @Size(max = 30) String utilityType,
            @NotBlank @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "phải có dạng 2026-11") String billingCycle,
            LocalDate dueDate,
            @NotEmpty @Valid List<MeterEntry> entries
    ) {}

    /** Bảng giá mới. Các bậc bắt đầu từ 0 và nối tiếp nhau; chỉ bậc cuối được để trống mức trên. */
    public record TariffUpdateRequest(
            @NotBlank @Size(max = 30) String utilityType,
            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal vatPercent,
            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal envFeePercent,
            @Size(max = 255) String note,
            @NotEmpty @Size(max = 20) @Valid List<TariffTierInput> tiers
    ) {}

    public record TariffTierInput(
            @NotNull @DecimalMin("0") BigDecimal fromQty,
            @DecimalMin("0") BigDecimal toQty,
            @NotNull @DecimalMin("0") @DecimalMax("100000000") BigDecimal unitPrice
    ) {}
}
