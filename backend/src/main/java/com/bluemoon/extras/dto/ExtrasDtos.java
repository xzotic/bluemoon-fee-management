package com.bluemoon.extras.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class ExtrasDtos {

    // ---------- Vehicles ----------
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

    // ---------- Parking fee ----------
    /** billingCycle is "yyyy-MM", the same format the fee module already uses (e.g. 2026-11). */
    public record ParkingGenerateRequest(
            @NotBlank @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "must look like 2026-11") String billingCycle,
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
            BigDecimal totalAmount
    ) {}

    // ---------- Electricity / water / internet ----------
    /** One household's amount for the month, copied from the provider's notice. */
    public record UtilityEntry(
            @NotNull Long householdId,
            @DecimalMin("0") @DecimalMax("1000000000") BigDecimal amount
    ) {}

    public record UtilitySaveRequest(
            @NotBlank @Size(max = 30) String utilityType,
            @NotBlank @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "must look like 2026-11") String billingCycle,
            LocalDate dueDate,
            @NotEmpty @Valid List<UtilityEntry> entries
    ) {}

    /** One line of the entry grid: every household, with its amount if one was already entered. */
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
            List<String> warnings
    ) {}

    /** Result of deleting one month's fee item (parking, electricity, ...) together with its collections. */
    public record DeleteFeeResult(
            Long feeItemId,
            String feeItemName,
            int removedCollections
    ) {}

    // ---------- Meter readings (electricity, water) ----------
    public record TariffTier(int tierNo, BigDecimal fromQty, BigDecimal toQty, BigDecimal unitPrice) {}

    public record TariffView(
            String utilityType,
            String unit,
            BigDecimal vatPercent,
            BigDecimal envFeePercent,
            String note,
            List<TariffTier> tiers
    ) {}

    /** One household on the meter-reading sheet; the index fields are null until a reading is entered. */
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
            /** A later month already continues from this reading, so it can no longer change. */
            boolean lockedByLaterMonth
    ) {}

    /** previousIndex is only used for a household's very first reading; later months continue from the last one. */
    public record MeterEntry(
            @NotNull Long householdId,
            @DecimalMin("0") BigDecimal previousIndex,
            @DecimalMin("0") BigDecimal currentIndex
    ) {}

    public record MeterSaveRequest(
            @NotBlank @Size(max = 30) String utilityType,
            @NotBlank @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "must look like 2026-11") String billingCycle,
            LocalDate dueDate,
            @NotEmpty @Valid List<MeterEntry> entries
    ) {}

    /** New price list of a metered utility. Tiers must start at 0 and follow on from each other; only the last is open-ended. */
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
