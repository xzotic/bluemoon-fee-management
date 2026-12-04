package com.bluemoon.resident.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class ResidentDtos {

    // ---------- Apartment ----------
    public record ApartmentRequest(
            @NotBlank @Size(max = 20) String roomCode,
            @NotNull @Min(1) Integer floorNumber,
            @NotNull @DecimalMin("0.01") BigDecimal areaM2,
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
            @Size(max = 20) String phone,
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
            @Size(max = 20) String idNumber,
            LocalDate dateOfBirth,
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

    // ---------- Search / filter helpers ----------
    public record SearchResult(
            List<ApartmentResponse> apartments,
            List<HouseholdResponse> households,
            List<ResidentResponse> residents
    ) {}
}
