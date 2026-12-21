package com.lab.pricing.core.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.FxQuote;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;

class LegacyCharacterizationTest {

    private static final Currency EUR = Currency.getInstance("EUR");

    @Test
    void locksPerLineHalfUpAndRepeatedFixedDiscountQuirk() {
        OrderContext order =
                new OrderContext("golden-001", Bucket.TOURS,
                        List.of(item("tour-a", "10.00", true), item("tour-b", "20.00", true)),
                        new BigDecimal("10"), new Money(new BigDecimal("1.00"), EUR),
                        new BigDecimal("0.19"), false, null, EUR);

        LegacyInventoryPricer.Result result = new LegacyInventoryPricer().price(order);

        assertDecimalEquals("30.00", result.breakdown().base());
        assertDecimalEquals("5.00", result.breakdown().discount());
        assertDecimalEquals("4.75", result.breakdown().tax());
        assertDecimalEquals("29.75", result.breakdown().finalTotal());
        assertEquals("legacy-v1", result.breakdown().ruleVersion());
        assertFalse(result.hasInputAnomaly());
    }

    @Test
    void malformedPromoIsIgnoredAndReportedInsteadOfFailingPricing() {
        OrderContext order = simpleOrder(null, null);

        LegacyInventoryPricer.Result result =
                new LegacyInventoryPricer().price(order, "not-a-number");

        assertDecimalEquals("10.00", result.breakdown().finalTotal());
        assertTrue(result.hasInputAnomaly());
        assertEquals("Malformed promo percentage; treated as zero.", result.anomalies().getFirst());
    }

    @Test
    void missingPromoIsIgnoredAndReportedInsteadOfFailingPricing() {
        OrderContext order = simpleOrder(null, null);

        LegacyInventoryPricer.Result result = new LegacyInventoryPricer().price(order);

        assertDecimalEquals("10.00", result.breakdown().finalTotal());
        assertTrue(result.hasInputAnomaly());
        assertEquals("Missing promo percentage; treated as zero.", result.anomalies().getFirst());
    }

    @Test
    void canUseConfiguredStaleFxRate() {
        Currency pln = Currency.getInstance("PLN");
        FxQuote currentQuote =
                new FxQuote(EUR, pln, new BigDecimal("4.20"),
                        java.time.Instant.parse("2026-12-19T10:00:00Z"), BigDecimal.ZERO);
        FxQuote staleQuote =
                new FxQuote(EUR, pln, new BigDecimal("4.00"),
                        java.time.Instant.parse("2026-12-18T10:00:00Z"), BigDecimal.ZERO);
        OrderContext order =
                new OrderContext("golden-fx", Bucket.TICKETS,
                        List.of(
                                new OrderItem("ticket-a", new Money(new BigDecimal("10.00"), EUR),
                                        1, false)),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, currentQuote, pln);

        LegacyInventoryPricer.Result result =
                new LegacyInventoryPricer(LegacyInventoryPricer.Mode.HALF_UP_PER_LINE, staleQuote)
                        .price(order);

        assertDecimalEquals("4.00", result.breakdown().fxRate());
        assertDecimalEquals("40.00", result.breakdown().finalTotal());
        assertEquals(staleQuote, result.fxQuoteUsed());
    }

    @Test
    void extractsVatFromTaxInclusiveGrossPrice() {
        OrderContext order =
                new OrderContext("golden-gross", Bucket.TICKETS,
                        List.of(item("ticket-gross", "119.00", true)), BigDecimal.ZERO, null,
                        new BigDecimal("0.19"), true, null, EUR);

        LegacyInventoryPricer.Result result = new LegacyInventoryPricer().price(order);

        assertDecimalEquals("19.00", result.breakdown().tax());
        assertDecimalEquals("119.00", result.breakdown().finalTotal());
    }

    @Test
    void doubleModePreservesFloatingPointDriftInTheBaseSnapshot() {
        OrderContext order =
                new OrderContext("golden-double", Bucket.TOURS,
                        List.of(
                                item("tour-a", "0.10", false),
                                item("tour-b", "0.10", false),
                                item("tour-c", "0.10", false)),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, null, EUR);

        LegacyInventoryPricer.Result result =
                new LegacyInventoryPricer(LegacyInventoryPricer.Mode.DOUBLE_DRIFT, null)
                        .price(order);

        assertEquals("0.30000000000000004", result.breakdown().base().toString());
        assertDecimalEquals("0.30", result.breakdown().finalTotal());
    }

    @Test
    void tolerantPromoParsingClampsNegativeAndOverHundredValues() {
        OrderContext order = simpleOrder(null, null);

        LegacyInventoryPricer.Result negative = new LegacyInventoryPricer().price(order, "-5");
        LegacyInventoryPricer.Result overHundred = new LegacyInventoryPricer().price(order, "150");
        LegacyInventoryPricer.Result blank = new LegacyInventoryPricer().price(order, "  ");

        assertDecimalEquals("10.00", negative.breakdown().finalTotal());
        assertDecimalEquals("0.00", overHundred.breakdown().finalTotal());
        assertDecimalEquals("10.00", blank.breakdown().finalTotal());
        assertTrue(negative.hasInputAnomaly());
        assertTrue(overHundred.hasInputAnomaly());
        assertTrue(blank.hasInputAnomaly());
    }

    @Test
    void clampsNegativeAndExcessiveFixedDiscountsPerLine() {
        OrderContext negativeDiscount =
                simpleOrder(BigDecimal.ZERO, new Money(new BigDecimal("-1.00"), EUR));
        OrderContext excessiveDiscount =
                simpleOrder(BigDecimal.ZERO, new Money(new BigDecimal("100.00"), EUR));

        LegacyInventoryPricer.Result negative = new LegacyInventoryPricer().price(negativeDiscount);
        LegacyInventoryPricer.Result excessive =
                new LegacyInventoryPricer().price(excessiveDiscount);

        assertDecimalEquals("10.00", negative.breakdown().finalTotal());
        assertDecimalEquals("0.00", excessive.breakdown().finalTotal());
    }

    @Test
    void validatesStaleFxAndOrderCurrencyContracts() {
        Currency pln = Currency.getInstance("PLN");
        Currency usd = Currency.getInstance("USD");
        FxQuote staleQuote =
                new FxQuote(EUR, pln, new BigDecimal("4.00"),
                        java.time.Instant.parse("2026-12-18T10:00:00Z"), BigDecimal.ZERO);
        FxQuote currentQuote =
                new FxQuote(EUR, pln, new BigDecimal("4.20"),
                        java.time.Instant.parse("2026-12-19T10:00:00Z"), BigDecimal.ZERO);
        FxQuote wrongStaleQuote =
                new FxQuote(usd, pln, new BigDecimal("4.00"),
                        java.time.Instant.parse("2026-12-18T10:00:00Z"), BigDecimal.ZERO);
        OrderContext noCurrentQuote =
                new OrderContext("missing-current-fx", Bucket.TICKETS, List.of(
                        new OrderItem("ticket", new Money(new BigDecimal("10.00"), EUR), 1, false)),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, null, pln);
        OrderContext negativeVat =
                new OrderContext("negative-vat", Bucket.TICKETS,
                        List.of(item("ticket", "10.00", true)), BigDecimal.ZERO, null,
                        new BigDecimal("-0.01"), false, null, EUR);
        OrderContext noFxQuoteForConversion =
                new OrderContext("missing-fx-quote", Bucket.TICKETS, List.of(
                        new OrderItem("ticket", new Money(new BigDecimal("10.00"), EUR), 1, false)),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, null, pln);
        OrderContext wrongFxSource =
                new OrderContext("wrong-fx-source", Bucket.TICKETS, List.of(
                        new OrderItem("ticket", new Money(new BigDecimal("10.00"), usd), 1, false)),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, currentQuote, pln);
        OrderContext wrongFxTarget =
                new OrderContext("wrong-fx-target", Bucket.TICKETS, List.of(
                        new OrderItem("ticket", new Money(new BigDecimal("10.00"), EUR), 1, false)),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, currentQuote, usd);
        OrderContext wrongDiscountCurrency =
                simpleOrder(BigDecimal.ZERO, new Money(new BigDecimal("1.00"), usd));
        Currency undefinedScale = Currency.getInstance("XXX");
        OrderContext noFractionDigits =
                new OrderContext("undefined-currency-scale", Bucket.TICKETS, List.of(),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, null, undefinedScale);

        assertThrows(
                IllegalArgumentException.class,
                () -> new LegacyInventoryPricer(LegacyInventoryPricer.Mode.HALF_UP_PER_LINE,
                        staleQuote).price(noCurrentQuote));
        assertThrows(
                IllegalArgumentException.class,
                () -> new LegacyInventoryPricer(LegacyInventoryPricer.Mode.HALF_UP_PER_LINE,
                        wrongStaleQuote).price(
                                new OrderContext("stale-currency-mismatch", Bucket.TICKETS, List.of(
                                        new OrderItem("ticket",
                                                new Money(new BigDecimal("10.00"), EUR), 1, false)),
                                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, currentQuote,
                                        pln)));
        assertThrows(
                IllegalArgumentException.class,
                () -> new LegacyInventoryPricer().price(noFxQuoteForConversion));
        assertThrows(
                IllegalArgumentException.class,
                () -> new LegacyInventoryPricer().price(wrongFxSource));
        assertThrows(
                IllegalArgumentException.class,
                () -> new LegacyInventoryPricer().price(wrongFxTarget));
        assertThrows(
                IllegalArgumentException.class,
                () -> new LegacyInventoryPricer().price(negativeVat));
        assertThrows(
                IllegalArgumentException.class,
                () -> new LegacyInventoryPricer().price(wrongDiscountCurrency));
        assertThrows(
                IllegalArgumentException.class,
                () -> new LegacyInventoryPricer().price(noFractionDigits));
    }

    private static OrderItem item(String sku, String amount, boolean taxable) {
        return new OrderItem(sku, new Money(new BigDecimal(amount), EUR), 1, taxable);
    }

    private static OrderContext simpleOrder(BigDecimal promoPct, Money fixedDiscount) {
        return new OrderContext("golden-simple", Bucket.EXCURSIONS,
                List.of(item("excursion-a", "10.00", false)), promoPct, fixedDiscount,
                BigDecimal.ZERO, false, null, EUR);
    }

    private static void assertDecimalEquals(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
