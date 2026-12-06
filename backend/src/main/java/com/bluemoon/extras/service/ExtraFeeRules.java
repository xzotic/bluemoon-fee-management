package com.bluemoon.extras.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Constants and small validators shared by the v2.0 services (one place for every business number). */
public final class ExtraFeeRules {

    private ExtraFeeRules() {}

    // Vehicle types and monthly price per vehicle (VND), from the assignment statement.
    public static final String MOTORBIKE = "MOTORBIKE";
    public static final String CAR = "CAR";
    public static final Set<String> VEHICLE_TYPES = Set.of(MOTORBIKE, CAR);
    public static final BigDecimal MOTORBIKE_FEE = new BigDecimal("70000.00");
    public static final BigDecimal CAR_FEE = new BigDecimal("1200000.00");

    // New values written into fee_items.category / fee_items.billing_type by this module.
    public static final String PARKING = "PARKING";
    public static final String ELECTRICITY = "ELECTRICITY";
    public static final String WATER = "WATER";
    public static final String INTERNET = "INTERNET";
    public static final Set<String> UTILITY_TYPES = Set.of(ELECTRICITY, WATER, INTERNET);
    /** Amount = sum of the household's registered vehicles. */
    public static final String BILLING_PER_VEHICLE = "PER_VEHICLE";
    /** Amount typed in by the board from the provider's notice. */
    public static final String BILLING_MANUAL = "MANUAL";

    private static final Pattern CYCLE = Pattern.compile("\\d{4}-(0[1-9]|1[0-2])");

    public static String vehicleType(String raw) {
        String t = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!VEHICLE_TYPES.contains(t)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid vehicle type. Allowed: " + VEHICLE_TYPES);
        }
        return t;
    }

    public static String utilityType(String raw) {
        String t = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!UTILITY_TYPES.contains(t)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid utility type. Allowed: " + UTILITY_TYPES);
        }
        return t;
    }

    public static String billingCycle(String raw) {
        String c = raw == null ? "" : raw.trim();
        if (!CYCLE.matcher(c).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Billing cycle must look like 2026-11");
        }
        return c;
    }

    public static String licensePlate(String raw) {
        return raw.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    public static BigDecimal monthlyFee(String vehicleType) {
        return MOTORBIKE.equals(vehicleType) ? MOTORBIKE_FEE : CAR_FEE;
    }

    /** "2026-11" -> "tháng 11/2026". */
    public static String monthLabel(String cycle) {
        return "tháng " + Integer.parseInt(cycle.substring(5)) + "/" + cycle.substring(0, 4);
    }

    public static String utilityLabel(String utilityType) {
        return switch (utilityType) {
            case ELECTRICITY -> "Tiền điện";
            case WATER -> "Tiền nước";
            default -> "Phí internet";
        };
    }
}
