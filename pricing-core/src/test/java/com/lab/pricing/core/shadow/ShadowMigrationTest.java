package com.lab.pricing.core.shadow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.FxQuote;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.model.PriceAuditRecord;
import com.lab.pricing.core.model.PriceBreakdown;
import com.lab.pricing.core.model.RoundingContract;
import com.lab.pricing.core.model.TaxMode;
import com.lab.pricing.workflow.routing.PricingMigrationRouter;
import com.lab.pricing.workflow.routing.PricingMode;
import com.lab.pricing.workflow.routing.PricingRoute;
import com.lab.pricing.core.pricing.LegacyInventoryPricer;
import com.lab.pricing.core.pricing.NewPricingService;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ShadowMigrationTest {

    private static final Currency EUR = Currency.getInstance("EUR");
    private static final Currency PLN = Currency.getInstance("PLN");
    private static final Instant CURRENT_FX_TIME = Instant.parse("2026-12-19T10:00:00Z");
    private static final Instant STALE_FX_TIME = Instant.parse("2026-12-18T10:00:00Z");

    @Test
    void comparesTwentyThousandSeededOrdersAndExercisesEveryDiffType() {
        Random random = new Random(20261220L);
        LegacyInventoryPricer regularLegacy = new LegacyInventoryPricer();
        NewPricingService next =
                new NewPricingService(RoundingMode.HALF_UP, RoundingContract.LINE_ITEM,
                        "pricing-shadow-v1");
        ShadowComparator comparator = new ShadowComparator();
        Set<Bucket> seenBuckets = EnumSet.noneOf(Bucket.class);
        Set<DiffType> seenDiffTypes = EnumSet.noneOf(DiffType.class);
        List<ShadowBatchRunner.Scenario> matchingEurScenarios = new ArrayList<>();

        for (int index = 0; index < 20_000; index++) {
            Bucket bucket = Bucket.values()[index % Bucket.values().length];
            boolean injectFxSkew = index % 23 == 0;
            boolean injectDirtyPromo = !injectFxSkew && index % 19 == 0;
            BigDecimal promoPct = injectDirtyPromo ? new BigDecimal("25") : BigDecimal.ZERO;
            Currency targetCurrency = injectFxSkew ? PLN : EUR;
            FxQuote currentQuote = injectFxSkew ? quote(EUR, PLN, "4.20", CURRENT_FX_TIME) : null;
            OrderContext context =
                    order(
                            "seeded-order-" + index,
                            bucket,
                            randomPrice(random),
                            random.nextInt(1, 4),
                            promoPct,
                            random.nextBoolean() ? new BigDecimal("0.19") : new BigDecimal("0.23"),
                            random.nextBoolean(),
                            currentQuote,
                            targetCurrency);
            LegacyInventoryPricer.Result legacy;
            if (injectFxSkew) {
                FxQuote staleQuote = quote(EUR, PLN, "4.00", STALE_FX_TIME);
                legacy =
                        new LegacyInventoryPricer(LegacyInventoryPricer.Mode.HALF_UP_PER_LINE,
                                staleQuote).price(context);
            } else if (injectDirtyPromo) {
                legacy = regularLegacy.price(context, "invalid-promo");
            } else {
                legacy = regularLegacy.price(context);
            }

            NewPricingService.PricingResult newResult = next.price(context);
            ShadowDiff diff = comparator.compare(legacy, newResult);
            seenBuckets.add(bucket);
            seenDiffTypes.add(diff.type());

            if (targetCurrency.equals(EUR) && diff.type() == DiffType.MATCH
                    && matchingEurScenarios.size() < 5) {
                matchingEurScenarios.add(new ShadowBatchRunner.Scenario(legacy, newResult, EUR));
            }
        }

        addCuratedDiffTypes(comparator, seenDiffTypes);

        assertEquals(4, seenBuckets.size());
        assertTrue(seenDiffTypes.containsAll(EnumSet.allOf(DiffType.class)));
        assertTrue(matchingEurScenarios.size() >= 1);
        assertMigrationRouterSafety();
        assertGateOutput(matchingEurScenarios);
    }

    private void assertMigrationRouterSafety() {
        PricingMigrationRouter router = new PricingMigrationRouter();
        for (Bucket bucket : Bucket.values()) {
            router.configure(
                    bucket,
                    new PricingMigrationRouter.BucketConfiguration(PricingMode.NEW_ONLY, 100));
            assertEquals(
                    PricingRoute.NEW,
                    router.route("rollout-" + bucket, bucket).primaryRoute());
        }

        router.setKillSwitch(true);
        for (Bucket bucket : Bucket.values()) {
            assertEquals(
                    PricingRoute.LEGACY,
                    router.route("rollback-" + bucket, bucket).primaryRoute());
        }
    }

    private void assertGateOutput(List<ShadowBatchRunner.Scenario> matchingScenarios) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ShadowBatchRunner.Summary summary =
                new ShadowBatchRunner()
                        .run(matchingScenarios, new BigDecimal("0.01"), new PrintStream(bytes));

        assertTrue(summary.gatePassed());
        assertTrue(bytes.toString().contains("Gate (<0.01% for both rates): PASS"));
    }

    private void addCuratedDiffTypes(ShadowComparator comparator, Set<DiffType> seenDiffTypes) {
        PriceBreakdown legacyBreakdown =
                breakdown("1000.00", "1000.00", RoundingMode.HALF_UP, "legacy-v1");
        PriceBreakdown nextBreakdown =
                breakdown("1000.01", "1000.01", RoundingMode.HALF_EVEN, "pricing-v1");
        NewPricingService.PricingResult next = fakeNext(nextBreakdown, null);
        seenDiffTypes.add(
                comparator.compare(
                        new LegacyInventoryPricer.Result(legacyBreakdown, List.of(), null),
                        next).type());

        PriceBreakdown zeroLegacy = breakdown("0.00", "0.00", RoundingMode.HALF_UP, "legacy-v1");
        PriceBreakdown nonZeroNext =
                breakdown("10.00", "10.00", RoundingMode.HALF_UP, "pricing-v1");
        seenDiffTypes.add(
                comparator.compare(
                        new LegacyInventoryPricer.Result(zeroLegacy, List.of(), null),
                        fakeNext(nonZeroNext, null)).type());
        seenDiffTypes.add(
                comparator.compare(
                        new LegacyInventoryPricer.Result(
                                breakdown("1", "1", RoundingMode.HALF_UP, "legacy-v1"),
                                List.of("Malformed promo."), null),
                        fakeNext(breakdown("2", "2", RoundingMode.HALF_EVEN, "pricing-v1"), null))
                        .type());
        seenDiffTypes.add(
                comparator.compare(
                        new LegacyInventoryPricer.Result(
                                breakdown("1", "1", RoundingMode.HALF_UP, "legacy-v1"), List.of(),
                                null),
                        fakeNext(breakdown("1", "1", RoundingMode.HALF_UP, "pricing-v1"), null))
                        .type());
    }

    private NewPricingService.PricingResult fakeNext(PriceBreakdown breakdown, FxQuote quote) {
        OrderContext inputs =
                order(
                        "curated-order",
                        Bucket.TOURS,
                        "0.00",
                        1,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        false,
                        quote,
                        quote == null ? EUR : quote.to());
        Money total = new Money(breakdown.finalTotal(), inputs.targetCurrency(), breakdown.mode());
        PriceAuditRecord audit =
                new PriceAuditRecord(inputs.orderId(), breakdown.ruleVersion(), inputs, quote,
                        List.of(), TaxMode.TAX_EXCLUSIVE, breakdown.mode(),
                        RoundingContract.CART_LEVEL, total, CURRENT_FX_TIME);
        return new NewPricingService.PricingResult(breakdown, audit);
    }

    private PriceBreakdown breakdown(String base, String total, RoundingMode mode, String version) {
        return new PriceBreakdown(new BigDecimal(base), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ONE, new BigDecimal(total), mode, version);
    }

    private OrderContext order(
            String orderId,
            Bucket bucket,
            String unitPrice,
            int quantity,
            BigDecimal promoPct,
            BigDecimal vatRate,
            boolean taxInclusive,
            FxQuote fxQuote,
            Currency targetCurrency) {
        OrderItem item =
                new OrderItem("sku-" + orderId, new Money(new BigDecimal(unitPrice),
                        fxQuote == null ? targetCurrency : fxQuote.from()), quantity, true);
        return new OrderContext(orderId, bucket, List.of(item), promoPct, null, vatRate,
                taxInclusive, fxQuote, targetCurrency);
    }

    private String randomPrice(Random random) {
        return BigDecimal.valueOf(random.nextInt(100, 100_000), 2).toPlainString();
    }

    private FxQuote quote(Currency from, Currency to, String rate, Instant asOf) {
        return new FxQuote(from, to, new BigDecimal(rate), asOf, BigDecimal.ZERO);
    }
}
