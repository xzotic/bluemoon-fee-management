package com.bluemoon.resident.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public class ResidentDtos {

    // Phone: optional, digits and + ( ) - space, 8 to 20 characters
    private static final String PHONE_REGEX = "^$|^[0-9+()\\-\\s]{8,20}$";
    // ID number: optional, 9 digits (old CMND) or 12 digits (CCCD)
    private static final String ID_NUMBER_REGEX = "^$|^([0-9]{9}|[0-9]{12})$";

    // ---------- Apartment ----------
    public record ApartmentRequest(
            @NotBlank @Size(max = 20) String roomCode,
            @NotNull @Min(1) @Max(30) Integer floorNumber,
            @NotNull @DecimalMin("0.01") @DecimalMax("1000") BigDecimal areaM2,
            @NotBlank @Size(max = 30) String apartmentType,
            @Size(max = 100) String ownerName
    ) {}

    public record ApartmentResponse(
            Long id,
            String roomCode,
            Integer floorNumber,
            BigDecimal areaM2,
            String apartmentType,
            String ownerName
    ) {}

    // ---------- Household ----------
    public record HouseholdRequest(
            @NotNull Long apartmentId,
            @NotBlank @Size(max = 100) String headOfHousehold,
            @Size(max = 20) @Pattern(regexp = PHONE_REGEX, message = "invalid phone number") String phone,
            LocalDate moveInDate
    ) {}

    public record HouseholdResponse(
            Long id,
            Long apartmentId,
            String roomCode,
            Integer floorNumber,
            BigDecimal areaM2,
            String headOfHousehold,
            String phone,
            LocalDate moveInDate,
            int memberCount
    ) {}

    // ---------- Resident ----------
    public record ResidentRequest(
            @NotNull Long householdId,
            @NotBlank @Size(max = 100) String fullName,
            @Pattern(regexp = ID_NUMBER_REGEX, message = "ID number must be 9 or 12 digits") String idNumber,
            @Past(message = "date of birth must be in the past") LocalDate dateOfBirth,
            @NotBlank @Size(max = 30) String residencyStatus,
            @Size(max = 255) String note
    ) {}

    public record ResidentResponse(
            Long id,
            Long householdId,
            String roomCode,
            String headOfHousehold,
            String fullName,
            String idNumber,
            LocalDate dateOfBirth,
            String residencyStatus,
            String note
    ) {}

    // ---------- Residency changes (history) ----------
    public record ResidencyChangeRequest(
            @NotBlank @Size(max = 30) String changeType,
            @NotNull LocalDate fromDate,
            LocalDate toDate,
            @Size(max = 255) String reason
    ) {}

    public record ResidencyChangeResponse(
            Long id,
            Long residentId,
            String changeType,
            LocalDate fromDate,
            LocalDate toDate,
            String reason,
            String recordedBy,
            Instant createdAt
    ) {}

    // ---------- Search / filter helpers ----------
    public record SearchResult(
            List<ApartmentResponse> apartments,
            List<HouseholdResponse> households,
            List<ResidentResponse> residents
    ) {}
}
