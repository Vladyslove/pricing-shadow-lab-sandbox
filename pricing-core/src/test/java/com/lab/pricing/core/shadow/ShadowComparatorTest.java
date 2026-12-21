package com.lab.pricing.core.shadow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.FxQuote;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.PriceAuditRecord;
import com.lab.pricing.core.model.PriceBreakdown;
import com.lab.pricing.core.model.RoundingContract;
import com.lab.pricing.core.model.TaxMode;
import com.lab.pricing.core.pricing.LegacyInventoryPricer;
import com.lab.pricing.core.pricing.NewPricingService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShadowComparatorTest {

    private static final Currency EUR = Currency.getInstance("EUR");
    private static final Instant QUOTE_TIME = Instant.parse("2026-12-19T10:00:00Z");

    private final ShadowComparator comparator = new ShadowComparator();

    @Test
    void equalTotalsMatchButStillDescribeStructuredDifferences() {
        ShadowDiff diff =
                compare(
                        breakdown(
                                "100.00",
                                "0.00",
                                "0.00",
                                "100.00",
                                "legacy",
                                RoundingMode.HALF_UP),
                        breakdown(
                                "101.00",
                                "1.00",
                                "0.00",
                                "100.00",
                                "next",
                                RoundingMode.HALF_EVEN),
                        List.of(),
                        null,
                        null);

        assertEquals(DiffType.MATCH, diff.type());
        assertTrue(diff.note().contains("structured fields differ"));
        assertDecimalEquals("0.00", diff.absDelta());
    }

    @Test
    void prioritizesLegacyInputAnomaliesOverOtherMismatchTypes() {
        ShadowDiff diff =
                compare(
                        breakdown(
                                "100.00",
                                "0.00",
                                "0.00",
                                "100.00",
                                "legacy",
                                RoundingMode.HALF_UP),
                        breakdown("99.00", "0.00", "0.00", "99.00", "next", RoundingMode.HALF_EVEN),
                        List.of("Malformed promo percentage."),
                        null,
                        null);

        assertEquals(DiffType.DATA_DIRTINESS, diff.type());
    }

    @Test
    void classifiesDifferentFxRatesOrTimestampsAsFxSkew() {
        FxQuote oldQuote = quote("1.00", "2026-12-18T10:00:00Z");
        FxQuote currentQuote = quote("1.01", "2026-12-19T10:00:00Z");

        ShadowDiff diff =
                compare(
                        breakdown("100.00", "0.00", "0.00", "1.00", "legacy", RoundingMode.HALF_UP),
                        breakdown("101.00", "0.00", "0.00", "1.01", "next", RoundingMode.HALF_UP),
                        List.of(),
                        oldQuote,
                        currentQuote);

        assertEquals(DiffType.FX_SKEW, diff.type());
    }

    @Test
    void classifiesFxRateChangesEvenWhenQuoteTimestampMatches() {
        FxQuote oldQuote = quote("1.00", "2026-12-19T10:00:00Z");
        FxQuote newQuote = quote("1.01", "2026-12-19T10:00:00Z");

        ShadowDiff diff =
                compare(
                        breakdown(
                                "100.00",
                                "0.00",
                                "0.00",
                                "100.00",
                                "legacy",
                                RoundingMode.HALF_UP),
                        breakdown("101.00", "0.00", "0.00", "101.00", "next", RoundingMode.HALF_UP),
                        List.of(),
                        oldQuote,
                        newQuote);

        assertEquals(DiffType.FX_SKEW, diff.type());
    }

    @Test
    void classifiesMissingQuoteOnEitherSideAsFxSkew() {
        PriceBreakdown legacyBreakdown =
                breakdown("100.00", "0.00", "0.00", "100.00", "legacy", RoundingMode.HALF_UP);
        PriceBreakdown nextBreakdown =
                breakdown("101.00", "0.00", "0.00", "101.00", "next", RoundingMode.HALF_UP);
        FxQuote quote = quote("1.00", "2026-12-19T10:00:00Z");

        assertEquals(
                DiffType.FX_SKEW,
                compare(legacyBreakdown, nextBreakdown, List.of(), null, quote).type());
        assertEquals(
                DiffType.FX_SKEW,
                compare(legacyBreakdown, nextBreakdown, List.of(), quote, null).type());
    }

    @Test
    void matchNoteReportsExactMatchAndAllChangedBreakdownFields() {
        PriceBreakdown identical =
                breakdown("100.00", "0.00", "0.00", "100.00", "same", RoundingMode.HALF_UP);
        ShadowDiff exactMatch = compare(identical, identical, List.of(), null, null);
        ShadowDiff changedFields =
                compare(
                        identical,
                        breakdown(
                                "101.00",
                                "1.00",
                                "0.01",
                                "100.00",
                                "other",
                                RoundingMode.HALF_EVEN,
                                "1.01"),
                        List.of(),
                        null,
                        null);

        assertTrue(exactMatch.note().contains("breakdown match"));
        assertTrue(changedFields.note().contains("tax"));
        assertTrue(changedFields.note().contains("FX rate"));
    }

    @Test
    void classifiesZeroLegacyTotalWithNonZeroNextTotalAsLogicBug() {
        ShadowDiff diff =
                compare(
                        breakdown("0.00", "0.00", "0.00", "0.00", "legacy", RoundingMode.HALF_UP),
                        breakdown("10.00", "0.00", "0.00", "10.00", "next", RoundingMode.HALF_UP),
                        List.of(),
                        null,
                        null);

        assertEquals(DiffType.LOGIC_BUG, diff.type());
        assertDecimalEquals("1", diff.relDelta());
    }

    @Test
    void matchesTwoZeroTotalsAndDoesNotCallSmallDiffRoundingWithoutModeChange() {
        PriceBreakdown zero =
                breakdown("0.00", "0.00", "0.00", "0.00", "legacy", RoundingMode.HALF_UP);
        ShadowDiff zeroMatch = compare(zero, zero, List.of(), null, null);
        ShadowDiff smallLogicDiff =
                compare(
                        breakdown(
                                "1000.00",
                                "0.00",
                                "0.00",
                                "1000.00",
                                "legacy",
                                RoundingMode.HALF_UP),
                        breakdown(
                                "1000.01",
                                "0.00",
                                "0.00",
                                "1000.01",
                                "next",
                                RoundingMode.HALF_UP),
                        List.of(),
                        null,
                        null);

        assertEquals(DiffType.MATCH, zeroMatch.type());
        assertDecimalEquals("0", zeroMatch.relDelta());
        assertEquals(DiffType.LOGIC_BUG, smallLogicDiff.type());
    }

    @Test
    void classifiesSmallDifferencesWithDifferentRoundingModesAsRoundingDiff() {
        ShadowDiff diff =
                compare(
                        breakdown(
                                "1000.00",
                                "0.00",
                                "0.00",
                                "1000.00",
                                "legacy",
                                RoundingMode.HALF_UP),
                        breakdown(
                                "1000.01",
                                "0.00",
                                "0.00",
                                "1000.01",
                                "next",
                                RoundingMode.HALF_EVEN),
                        List.of(),
                        null,
                        null);

        assertEquals(DiffType.ROUNDING_DIFF, diff.type());
        assertDecimalEquals("0.00001", diff.relDelta());
    }

    @Test
    void classifiesUnexplainedLargeDifferenceAsLogicBug() {
        ShadowDiff diff =
                compare(
                        breakdown(
                                "100.00",
                                "0.00",
                                "0.00",
                                "100.00",
                                "legacy",
                                RoundingMode.HALF_UP),
                        breakdown("101.00", "0.00", "0.00", "101.00", "next", RoundingMode.HALF_UP),
                        List.of(),
                        null,
                        null);

        assertEquals(DiffType.LOGIC_BUG, diff.type());
    }

    private ShadowDiff compare(
            PriceBreakdown legacyBreakdown,
            PriceBreakdown nextBreakdown,
            List<String> anomalies,
            FxQuote legacyQuote,
            FxQuote nextQuote) {
        LegacyInventoryPricer.Result legacy =
                new LegacyInventoryPricer.Result(legacyBreakdown, anomalies, legacyQuote);
        NewPricingService.PricingResult next = nextResult(nextBreakdown, nextQuote);
        return comparator.compare(legacy, next);
    }

    private NewPricingService.PricingResult nextResult(PriceBreakdown breakdown, FxQuote quote) {
        OrderContext inputs =
                new OrderContext("comparison-order", Bucket.TOURS, List.of(), BigDecimal.ZERO, null,
                        BigDecimal.ZERO, false, quote, EUR);
        Money finalTotal = new Money(breakdown.finalTotal(), EUR, breakdown.mode());
        PriceAuditRecord audit =
                new PriceAuditRecord(inputs.orderId(), breakdown.ruleVersion(), inputs, quote,
                        List.of(), TaxMode.TAX_EXCLUSIVE, breakdown.mode(),
                        RoundingContract.CART_LEVEL, finalTotal, QUOTE_TIME);
        return new NewPricingService.PricingResult(breakdown, audit);
    }

    private PriceBreakdown breakdown(
            String base,
            String discount,
            String tax,
            String total,
            String version,
            RoundingMode mode) {
        return breakdown(base, discount, tax, total, version, mode, "1");
    }

    private PriceBreakdown breakdown(
            String base,
            String discount,
            String tax,
            String total,
            String version,
            RoundingMode mode,
            String fxRate) {
        return new PriceBreakdown(new BigDecimal(base), new BigDecimal(discount),
                new BigDecimal(tax), new BigDecimal(fxRate), new BigDecimal(total), mode, version);
    }

    private FxQuote quote(String rate, String asOf) {
        return new FxQuote(EUR, EUR, new BigDecimal(rate), Instant.parse(asOf), BigDecimal.ZERO);
    }

    private void assertDecimalEquals(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
