package com.lab.pricing.core.shadow;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.PriceAuditRecord;
import com.lab.pricing.core.model.PriceBreakdown;
import com.lab.pricing.core.model.RoundingContract;
import com.lab.pricing.core.model.TaxMode;
import com.lab.pricing.core.pricing.LegacyInventoryPricer;
import com.lab.pricing.core.pricing.NewPricingService;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShadowBatchRunnerTest {

    private static final Currency EUR = Currency.getInstance("EUR");
    private final ShadowBatchRunner runner = new ShadowBatchRunner();

    @Test
    void printsCountsBothDivergenceRatesMaximumDeltaAndGateResult() {
        List<ShadowBatchRunner.Scenario> scenarios =
                List.of(scenario("100.00", "100.00"), scenario("100.00", "101.00"));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        ShadowBatchRunner.Summary summary =
                runner.run(scenarios, new BigDecimal("0.01"), new PrintStream(bytes));

        String report = bytes.toString();
        assertFalse(summary.gatePassed());
        assertTrue(report.contains("Shadow comparison scenarios: 2"));
        assertTrue(report.contains("MATCH: 1"));
        assertTrue(report.contains("LOGIC_BUG: 1"));
        assertTrue(report.contains("Mismatch rate: 50.00000000%"));
        assertTrue(report.contains("Monetary divergence: 0.50000000%"));
        assertTrue(report.contains("Maximum absolute delta: 1.00 EUR"));
        assertTrue(report.contains("Gate (<0.01% for both rates): FAIL"));
    }

    @Test
    void passesGateWhenAllComparisonsMatch() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        ShadowBatchRunner.Summary summary =
                runner.run(
                        List.of(scenario("10.00", "10.00")),
                        new BigDecimal("0.01"),
                        new PrintStream(bytes));

        assertTrue(summary.gatePassed());
        assertTrue(bytes.toString().contains("Gate (<0.01% for both rates): PASS"));
    }

    @Test
    void rejectsEmptyBatchesAndMixedCurrencies() {
        assertThrows(
                IllegalArgumentException.class,
                () -> runner.run(List.of(), new BigDecimal("0.01"), System.out));
        assertThrows(
                IllegalArgumentException.class,
                () -> runner.run(
                        List.of(scenario("10.00", "10.00"), scenario("10.00", "10.00", "USD")),
                        new BigDecimal("0.01"),
                        System.out));
        assertThrows(
                IllegalArgumentException.class,
                () -> runner.run(List.of(scenario("10.00", "10.00")), BigDecimal.ZERO, System.out));
    }

    @Test
    void handlesZeroLegacyDenominatorForEqualAndDifferentTotals() {
        ByteArrayOutputStream equalBytes = new ByteArrayOutputStream();
        ShadowBatchRunner.Summary equalTotals =
                runner.run(
                        List.of(scenario("0.00", "0.00")),
                        new BigDecimal("0.01"),
                        new PrintStream(equalBytes));
        ByteArrayOutputStream differentBytes = new ByteArrayOutputStream();
        ShadowBatchRunner.Summary differentTotals =
                runner.run(
                        List.of(scenario("0.00", "1.00")),
                        new BigDecimal("0.01"),
                        new PrintStream(differentBytes));

        assertTrue(equalTotals.gatePassed());
        assertFalse(differentTotals.gatePassed());
        assertTrue(differentBytes.toString().contains("Monetary divergence: 100.00000000%"));
    }

    private ShadowBatchRunner.Scenario scenario(String legacyTotal, String nextTotal) {
        return scenario(legacyTotal, nextTotal, "EUR");
    }

    private ShadowBatchRunner.Scenario scenario(
            String legacyTotal,
            String nextTotal,
            String currencyCode) {
        Currency currency = Currency.getInstance(currencyCode);
        PriceBreakdown legacyBreakdown = breakdown(legacyTotal, "legacy-v1");
        PriceBreakdown nextBreakdown = breakdown(nextTotal, "pricing-v1");
        LegacyInventoryPricer.Result legacy =
                new LegacyInventoryPricer.Result(legacyBreakdown, List.of(), null);
        OrderContext inputs =
                new OrderContext("batch-order", Bucket.TOURS, List.of(), BigDecimal.ZERO, null,
                        BigDecimal.ZERO, false, null, currency);
        Money finalTotal = new Money(new BigDecimal(nextTotal), currency, RoundingMode.HALF_EVEN);
        PriceAuditRecord audit =
                new PriceAuditRecord(inputs.orderId(), nextBreakdown.ruleVersion(), inputs, null,
                        List.of(), TaxMode.TAX_EXCLUSIVE, RoundingMode.HALF_EVEN,
                        RoundingContract.CART_LEVEL, finalTotal, java.time.Instant.now());
        NewPricingService.PricingResult next =
                new NewPricingService.PricingResult(nextBreakdown, audit);
        return new ShadowBatchRunner.Scenario(legacy, next, currency);
    }

    private PriceBreakdown breakdown(String total, String version) {
        return new PriceBreakdown(new BigDecimal(total), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ONE, new BigDecimal(total), RoundingMode.HALF_UP, version);
    }
}
