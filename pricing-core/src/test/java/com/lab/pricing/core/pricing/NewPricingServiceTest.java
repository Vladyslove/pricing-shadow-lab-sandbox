package com.lab.pricing.core.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.FxQuote;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.model.RoundingContract;
import com.lab.pricing.core.model.TaxMode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;

class NewPricingServiceTest {

    private static final Currency EUR = Currency.getInstance("EUR");

    private final NewPricingService service = new NewPricingService();

    @Test
    void subtotalUsesExactDecimalMultiplicationAndAddition() {
        OrderContext order =
                order(EUR, List.of(item("tour-a", "0.10", 3), item("tour-b", "0.20", 2)));

        Money subtotal = service.subtotal(order);

        assertEquals(EUR, subtotal.currency());
        assertDecimalEquals("0.70", subtotal.amount());
    }

    @Test
    void emptyOrderHasZeroSubtotalInTargetCurrency() {
        Money subtotal = service.subtotal(order(EUR, List.of()));

        assertEquals(EUR, subtotal.currency());
        assertDecimalEquals("0.00", subtotal.amount());
    }

    @Test
    void rejectsCurrencyConversionUntilFxStepIsImplemented() {
        Currency usd = Currency.getInstance("USD");
        OrderContext order = order(EUR, List.of(item("tour-us", "10.00", 1, usd)));

        assertThrows(IllegalArgumentException.class, () -> service.subtotal(order));
    }

    @Test
    void subtotalRejectsFxQuotesUntilConversionIsIncludedInSubtotal() {
        FxQuote quote =
                new FxQuote(EUR, EUR, BigDecimal.ONE, Instant.parse("2026-12-19T10:00:00Z"),
                        BigDecimal.ZERO);
        OrderContext order =
                new OrderContext("subtotal-with-quote", Bucket.TOURS,
                        List.of(item("tour-a", "10.00", 1)), BigDecimal.ZERO, null, BigDecimal.ZERO,
                        false, quote, EUR);

        assertThrows(IllegalArgumentException.class, () -> service.subtotal(order));
    }

    @Test
    void appliesPromoAndFixedDiscountOnceBeforeTax() {
        OrderContext order =
                new OrderContext("new-pricing-discounts", Bucket.TOURS,
                        List.of(item("tour-a", "10.00", 1), item("tour-b", "20.00", 1)),
                        new BigDecimal("10"), new Money(new BigDecimal("1.00"), EUR),
                        new BigDecimal("0.19"), false, null, EUR);

        NewPricingService.PricingResult result = service.price(order);

        assertDecimalEquals("30.00", result.breakdown().base());
        assertDecimalEquals("4.00", result.breakdown().discount());
        assertDecimalEquals("4.94", result.breakdown().tax());
        assertDecimalEquals("30.94", result.breakdown().finalTotal());
    }

    @Test
    void extractsVatFromGrossPriceWithoutAddingTaxAgain() {
        OrderContext order =
                new OrderContext("new-pricing-gross", Bucket.TICKETS,
                        List.of(item("ticket-a", "119.00", 1)), BigDecimal.ZERO, null,
                        new BigDecimal("0.19"), true, null, EUR);

        NewPricingService.PricingResult result = service.price(order);

        assertDecimalEquals("19.00", result.breakdown().tax());
        assertDecimalEquals("119.00", result.breakdown().finalTotal());
        assertEquals(TaxMode.TAX_INCLUSIVE, result.auditRecord().taxMode());
    }

    @Test
    void reportsLineItemAndCartLevelTaxRoundingSeparately() {
        OrderContext exclusiveOrder = taxRoundingOrder("0.23", false);
        OrderContext inclusiveOrder = taxRoundingOrder("0.19", true);
        NewPricingService cartService = pricingService(RoundingContract.CART_LEVEL);
        NewPricingService lineService = pricingService(RoundingContract.LINE_ITEM);

        assertDecimalEquals("0.01", cartService.price(exclusiveOrder).breakdown().tax());
        assertDecimalEquals("0.00", lineService.price(exclusiveOrder).breakdown().tax());
        assertDecimalEquals("0.01", cartService.price(inclusiveOrder).breakdown().tax());
        assertDecimalEquals("0.00", lineService.price(inclusiveOrder).breakdown().tax());
    }

    @Test
    void appliesFxRateAndProportionalSpreadAndRecordsTheQuote() {
        Currency pln = Currency.getInstance("PLN");
        FxQuote quote =
                new FxQuote(EUR, pln, new BigDecimal("4.00"), Instant.parse("2026-12-19T10:00:00Z"),
                        new BigDecimal("0.01"));
        OrderContext order =
                new OrderContext("new-pricing-fx", Bucket.EXCURSIONS,
                        List.of(item("tour-eur", "10.00", 1)), BigDecimal.ZERO, null,
                        BigDecimal.ZERO, false, quote, pln);

        NewPricingService.PricingResult result = service.price(order);

        assertDecimalEquals("4.04", result.breakdown().fxRate());
        assertDecimalEquals("40.40", result.breakdown().finalTotal());
        assertEquals(quote, result.auditRecord().fxQuote());
    }

    @Test
    void roundingModeControlsFxConversionAtCurrencyPrecision() {
        Currency pln = Currency.getInstance("PLN");
        FxQuote quote =
                new FxQuote(EUR, pln, new BigDecimal("0.5"), Instant.parse("2026-12-19T10:00:00Z"),
                        BigDecimal.ZERO);
        OrderContext order =
                new OrderContext("new-pricing-rounding", Bucket.TICKETS,
                        List.of(item("ticket-eur", "0.01", 1)), BigDecimal.ZERO, null,
                        BigDecimal.ZERO, false, quote, pln);

        assertDecimalEquals(
                "0.00",
                pricingService(RoundingContract.CART_LEVEL, RoundingMode.HALF_EVEN).price(order)
                        .breakdown().finalTotal());
        assertDecimalEquals(
                "0.01",
                pricingService(RoundingContract.CART_LEVEL, RoundingMode.HALF_UP).price(order)
                        .breakdown().finalTotal());
    }

    @Test
    void auditRecordReproducesThePriceUsingRecordedRules() {
        OrderContext order =
                new OrderContext("new-pricing-audit", Bucket.TOURS,
                        List.of(item("tour-a", "49.95", 2)), new BigDecimal("5"),
                        new Money(new BigDecimal("2.00"), EUR), new BigDecimal("0.19"), false, null,
                        EUR);
        NewPricingService original =
                pricingService(RoundingContract.LINE_ITEM, RoundingMode.HALF_UP);
        NewPricingService.PricingResult result = original.price(order);

        NewPricingService.PricingResult reproduced = original.reproduce(result.auditRecord());

        assertDecimalEquals(
                result.breakdown().finalTotal().toPlainString(),
                reproduced.breakdown().finalTotal());
        assertEquals(result.breakdown().ruleVersion(), reproduced.breakdown().ruleVersion());
        assertEquals(RoundingContract.LINE_ITEM, result.auditRecord().roundingContract());
    }

    @Test
    void rejectsMissingOrOutOfRangePromoDataInsteadOfSilentlyDefaulting() {
        assertThrows(IllegalArgumentException.class, () -> service.price(orderWithPromo(null)));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.price(orderWithPromo(new BigDecimal("-0.01"))));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.price(orderWithPromo(new BigDecimal("101"))));
    }

    @Test
    void rejectsNegativeVatAndNegativeUnitPrices() {
        OrderContext negativeVat =
                new OrderContext("negative-vat", Bucket.TOURS, List.of(item("tour-a", "10.00", 1)),
                        BigDecimal.ZERO, null, new BigDecimal("-0.01"), false, null, EUR);
        OrderContext negativePrice =
                new OrderContext("negative-price", Bucket.TOURS, List.of(
                        new OrderItem("tour-a", new Money(new BigDecimal("-10.00"), EUR), 1, true)),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, null, EUR);

        assertThrows(IllegalArgumentException.class, () -> service.price(negativeVat));
        assertThrows(IllegalArgumentException.class, () -> service.price(negativePrice));
    }

    @Test
    void rejectsInvalidFixedDiscountAndFxCurrencyPairs() {
        Currency usd = Currency.getInstance("USD");
        Currency pln = Currency.getInstance("PLN");
        OrderContext wrongDiscountCurrency =
                new OrderContext("wrong-discount-currency", Bucket.TOURS,
                        List.of(item("tour-a", "10.00", 1)), BigDecimal.ZERO,
                        new Money(new BigDecimal("1.00"), usd), BigDecimal.ZERO, false, null, EUR);
        OrderContext negativeDiscount =
                new OrderContext("negative-discount", Bucket.TOURS,
                        List.of(item("tour-a", "10.00", 1)), BigDecimal.ZERO,
                        new Money(new BigDecimal("-1.00"), EUR), BigDecimal.ZERO, false, null, EUR);
        FxQuote eurToPln =
                new FxQuote(EUR, pln, new BigDecimal("4.20"), Instant.parse("2026-12-19T10:00:00Z"),
                        BigDecimal.ZERO);
        OrderContext wrongFxSource =
                new OrderContext("wrong-fx-source", Bucket.TOURS,
                        List.of(item("tour-usd", "10.00", 1, usd)), BigDecimal.ZERO, null,
                        BigDecimal.ZERO, false, eurToPln, pln);
        OrderContext wrongFxTarget =
                new OrderContext("wrong-fx-target", Bucket.TOURS,
                        List.of(item("tour-eur", "10.00", 1)), BigDecimal.ZERO, null,
                        BigDecimal.ZERO, false, eurToPln, usd);

        assertThrows(IllegalArgumentException.class, () -> service.price(wrongDiscountCurrency));
        assertThrows(IllegalArgumentException.class, () -> service.price(negativeDiscount));
        assertThrows(IllegalArgumentException.class, () -> service.price(wrongFxSource));
        assertThrows(IllegalArgumentException.class, () -> service.price(wrongFxTarget));
    }

    @Test
    void handlesEmptyOrdersAndDoesNotTaxNonTaxableItems() {
        OrderContext empty = order(EUR, List.of());
        OrderContext nonTaxable =
                new OrderContext("non-taxable", Bucket.TICKETS,
                        List.of(
                                new OrderItem("ticket-exempt",
                                        new Money(new BigDecimal("10.00"), EUR), 1, false)),
                        BigDecimal.ZERO, null, new BigDecimal("0.23"), false, null, EUR);

        assertDecimalEquals("0.00", service.price(empty).breakdown().finalTotal());
        assertDecimalEquals("0.00", service.price(nonTaxable).breakdown().tax());
        assertDecimalEquals("10.00", service.price(nonTaxable).breakdown().finalTotal());
    }

    @Test
    void rejectsCurrenciesWithoutStandardFractionDigits() {
        Currency currencyWithoutMinorUnits = Currency.getInstance("XXX");
        OrderContext empty = order(currencyWithoutMinorUnits, List.of());

        assertThrows(IllegalArgumentException.class, () -> service.price(empty));
    }

    @Test
    void rejectsBlankRuleVersions() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new NewPricingService(RoundingMode.HALF_EVEN, RoundingContract.CART_LEVEL,
                        " "));
    }

    private static OrderContext order(Currency targetCurrency, List<OrderItem> items) {
        return new OrderContext("new-pricing-order", Bucket.TOURS, items, BigDecimal.ZERO, null,
                BigDecimal.ZERO, false, null, targetCurrency);
    }

    private static OrderContext orderWithPromo(BigDecimal promoPct) {
        return new OrderContext("new-pricing-invalid-promo", Bucket.TOURS,
                List.of(item("tour-a", "1.00", 1)), promoPct, null, BigDecimal.ZERO, false, null,
                EUR);
    }

    private static OrderContext taxRoundingOrder(String vatRate, boolean taxInclusive) {
        List<OrderItem> items =
                List.of(
                        item("small-a", "0.01", 1),
                        item("small-b", "0.01", 1),
                        item("small-c", "0.01", 1),
                        item("small-d", "0.01", 1),
                        item("small-e", "0.01", 1));
        return new OrderContext("new-pricing-tax-rounding", Bucket.TICKETS, items, BigDecimal.ZERO,
                null, new BigDecimal(vatRate), taxInclusive, null, EUR);
    }

    private static NewPricingService pricingService(RoundingContract contract) {
        return pricingService(contract, RoundingMode.HALF_EVEN);
    }

    private static NewPricingService pricingService(
            RoundingContract contract,
            RoundingMode roundingMode) {
        return new NewPricingService(roundingMode, contract, "pricing-test-v1");
    }

    private static OrderItem item(String sku, String amount, int qty) {
        return item(sku, amount, qty, EUR);
    }

    private static OrderItem item(String sku, String amount, int qty, Currency currency) {
        return new OrderItem(sku, new Money(new BigDecimal(amount), currency), qty, true);
    }

    private static void assertDecimalEquals(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
