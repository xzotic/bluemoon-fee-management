package com.bluemoon.extras.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Progressive (bậc thang) pricing, the way electricity and water bills are computed in Vietnam:
 * every tier only prices the part of the consumption that falls inside it, then VAT and the
 * environment fee are added on top of the total. Pure calculation, no Spring, so it is easy to test.
 *
 * A tier covers the quantities in (from, to]; {@code to == null} means "and above".
 * Money is rounded to whole dong, half up, line by line and for each surcharge, like a printed bill.
 */
public final class TieredPricing {

    private TieredPricing() {}

    public record Tier(BigDecimal from, BigDecimal to, BigDecimal unitPrice) {}

    /** One printed line: how much was used in a tier, at what price, and what it costs. */
    public record Line(BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount) {}

    public record Bill(
            BigDecimal consumption,
            List<Line> lines,
            BigDecimal base,
            BigDecimal vat,
            BigDecimal envFee,
            BigDecimal total) {}

    public static Bill price(List<Tier> tiers, BigDecimal consumption, BigDecimal vatPercent, BigDecimal envFeePercent) {
        if (consumption == null || consumption.signum() < 0) {
            throw new IllegalArgumentException("Consumption must not be negative");
        }
        List<Tier> sorted = new ArrayList<>(tiers);
        sorted.sort(Comparator.comparing(Tier::from));

        List<Line> lines = new ArrayList<>();
        BigDecimal base = BigDecimal.ZERO;
        for (Tier t : sorted) {
            BigDecimal upper = t.to() == null ? consumption : consumption.min(t.to());
            BigDecimal quantity = upper.subtract(t.from());
            if (quantity.signum() <= 0) {
                continue;
            }
            BigDecimal amount = quantity.multiply(t.unitPrice()).setScale(0, RoundingMode.HALF_UP);
            lines.add(new Line(quantity, t.unitPrice(), amount));
            base = base.add(amount);
        }
        BigDecimal vat = percentOf(base, vatPercent);
        BigDecimal env = percentOf(base, envFeePercent);
        return new Bill(consumption, lines, base, vat, env, base.add(vat).add(env));
    }

    private static BigDecimal percentOf(BigDecimal amount, BigDecimal percent) {
        if (percent == null) {
            return BigDecimal.ZERO;
        }
        return amount.multiply(percent).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
    }
}
