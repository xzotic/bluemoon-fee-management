package com.bluemoon.extras.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bluemoon.extras.service.TieredPricing.Bill;
import com.bluemoon.extras.service.TieredPricing.Tier;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Progressive pricing. The electricity figures are the 5-tier residential tariff in force from 01/11/2026. */
class TieredPricingTest {

    private static BigDecimal n(String v) {
        return new BigDecimal(v);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, n(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    private final List<Tier> electricity = List.of(
            new Tier(n("0"), n("100"), n("1901")),
            new Tier(n("100"), n("200"), n("2289")),
            new Tier(n("200"), n("400"), n("2894")),
            new Tier(n("400"), n("700"), n("3456")),
            new Tier(n("700"), null, n("3844")));

    private final List<Tier> water = List.of(
            new Tier(n("0"), n("10"), n("8500")),
            new Tier(n("10"), n("20"), n("9900")),
            new Tier(n("20"), n("30"), n("16000")),
            new Tier(n("30"), null, n("27000")));

    @Test
    void pricesEachTierOnlyForTheKilowattHoursInsideIt() {
        // 100 kWh at 1.901 + 100 kWh at 2.289 + 100 kWh at 2.894, the example EVN published
        Bill bill = TieredPricing.price(electricity, n("300"), n("0"), n("0"));

        assertEquals(3, bill.lines().size());
        assertMoney("190100", bill.lines().get(0).amount());
        assertMoney("228900", bill.lines().get(1).amount());
        assertMoney("289400", bill.lines().get(2).amount());
        assertMoney("708400", bill.base());
    }

    @Test
    void addsVatOnTopOfTheTierTotal() {
        Bill bill = TieredPricing.price(electricity, n("300"), n("8"), n("0"));

        assertMoney("56672", bill.vat());
        assertMoney("765072", bill.total());
    }

    @Test
    void addsVatAndEnvironmentFeeForWater() {
        // 10 m3 at 8.500 + 5 m3 at 9.900 = 134.500; VAT 5% = 6.725; environment fee 10% = 13.450
        Bill bill = TieredPricing.price(water, n("15"), n("5"), n("10"));

        assertMoney("134500", bill.base());
        assertMoney("6725", bill.vat());
        assertMoney("13450", bill.envFee());
        assertMoney("154675", bill.total());
    }

    @Test
    void theLastKilowattHourOfATierStillBelongsToThatTier() {
        assertMoney("190100", TieredPricing.price(electricity, n("100"), n("0"), n("0")).base());
        // the 101st kWh is the first one of tier 2
        assertMoney("192389", TieredPricing.price(electricity, n("101"), n("0"), n("0")).base());
    }

    @Test
    void usesTheOpenEndedTopTier() {
        assertMoney("2034600", TieredPricing.price(electricity, n("700"), n("0"), n("0")).base());
        assertMoney("3187800", TieredPricing.price(electricity, n("1000"), n("0"), n("0")).base());
    }

    @Test
    void acceptsDecimalConsumption() {
        // 10 m3 at 8.500 + 2,5 m3 at 9.900
        assertMoney("109750", TieredPricing.price(water, n("12.5"), n("0"), n("0")).base());
    }

    @Test
    void zeroConsumptionCostsNothing() {
        Bill bill = TieredPricing.price(electricity, n("0"), n("8"), n("0"));

        assertEquals(0, bill.lines().size());
        assertMoney("0", bill.total());
    }

    @Test
    void doesNotCareInWhichOrderTheTiersAreGiven() {
        List<Tier> shuffled = List.of(electricity.get(2), electricity.get(0), electricity.get(1));

        assertMoney("708400", TieredPricing.price(shuffled, n("300"), n("0"), n("0")).base());
    }

    @Test
    void rejectsNegativeConsumption() {
        assertThrows(IllegalArgumentException.class,
                () -> TieredPricing.price(electricity, n("-1"), n("0"), n("0")));
    }
}
