package com.bluemoon.fee.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class FeeDtos {

    // ---------- Khoản thu ----------
    public record FeeItemRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 30) String category,
            @NotBlank @Size(max = 30) String billingType,
            @NotNull @DecimalMin("0") @DecimalMax("100000000") BigDecimal unitPrice,
            @Size(max = 30) String billingCycle,
            @Size(max = 255) String description,
            LocalDate dueDate
    ) {}

    public record FeeItemResponse(
            Long id,
            String name,
            String category,
            String billingType,
            BigDecimal unitPrice,
            String billingCycle,
            String description,
            LocalDate dueDate,
            Long createdBy,
            String createdByName,
            LocalDateTime createdAt,
            long collectionCount
    ) {}

    // ---------- Thu phí theo hộ ----------
    /**
     * Gán một khoản thu cho một hộ.
     * Phí bắt buộc (theo m2): số tiền luôn tính từ diện tích căn hộ.
     * Khoản tự nguyện: amountDue là số tiền đóng góp (mặc định lấy số tiền gợi ý).
     * payNow=true thì ghi nhận đã nộp luôn.
     */
    public record CollectionCreateRequest(
            @NotNull Long feeItemId,
            @NotNull Long householdId,
            @DecimalMin("0.01") @DecimalMax("100000000000") BigDecimal amountDue,
            Boolean payNow
    ) {}

    public record CollectionResponse(
            Long id,
            Long feeItemId,
            String feeItemName,
            String category,
            String billingType,
            String billingCycle,
            LocalDate dueDate,
            Long householdId,
            String roomCode,
            String headOfHousehold,
            BigDecimal amountDue,
            BigDecimal amountPaid,
            BigDecimal amountRemaining,
            String status,
            LocalDateTime paidAt,
            Long collectedBy,
            String collectedByName
    ) {}

    public record GenerateResult(
            Long feeItemId,
            String feeItemName,
            int created,
            int skippedExisting,
            int totalHouseholds
    ) {}

    // ---------- Nộp tiền ----------
    public record PaymentRequest(
            @NotNull @DecimalMin("0.01") @DecimalMax("100000000000") BigDecimal amount,
            @Size(max = 255) String note
    ) {}

    public record PaymentResponse(
            Long id,
            Long collectionId,
            Long feeItemId,
            String feeItemName,
            Long householdId,
            String roomCode,
            String headOfHousehold,
            BigDecimal amount,
            LocalDateTime paidAt,
            Long collectedBy,
            String collectedByName,
            String note
    ) {}

    // ---------- Thông báo thu phí của một hộ ----------
    public record NoticeLine(
            Long collectionId,
            String feeItemName,
            String category,
            String billingCycle,
            LocalDate dueDate,
            BigDecimal amountDue,
            BigDecimal amountPaid,
            BigDecimal amountRemaining,
            String status
    ) {}

    public record HouseholdNotice(
            Long householdId,
            String roomCode,
            Integer floorNumber,
            BigDecimal areaM2,
            String headOfHousehold,
            String phone,
            String billingCycle,
            List<NoticeLine> lines,
            BigDecimal totalDue,
            BigDecimal totalPaid,
            BigDecimal totalRemaining
    ) {}
}
