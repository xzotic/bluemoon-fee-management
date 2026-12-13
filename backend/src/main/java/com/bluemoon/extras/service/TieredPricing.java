package com.bluemoon.extras.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Tính giá bậc thang như hóa đơn điện, nước ở Việt Nam: mỗi bậc chỉ tính phần lượng dùng nằm trong bậc đó,
 * sau đó cộng VAT và phí môi trường trên tổng. Chỉ là phép tính, không dùng Spring, nên dễ test.
 *
 * Một bậc áp cho khoảng (from, to]; {@code to == null} nghĩa là "trở lên".
 * Tiền làm tròn đến đồng (làm tròn nửa lên) theo từng dòng và từng khoản phụ phí, giống hóa đơn in ra.
 */
public final class TieredPricing {

    private TieredPricing() {}

    public record Tier(BigDecimal from, BigDecimal to, BigDecimal unitPrice) {}

    /** Một dòng trên hóa đơn: lượng dùng trong bậc, đơn giá và thành tiền. */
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
            throw new IllegalArgumentException("Lượng tiêu thụ không được âm");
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
