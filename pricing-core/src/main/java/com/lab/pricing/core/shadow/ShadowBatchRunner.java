package com.lab.pricing.core.shadow;

import com.lab.pricing.core.pricing.LegacyInventoryPricer;
import com.lab.pricing.core.pricing.NewPricingService;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ShadowBatchRunner {

    public record Scenario(LegacyInventoryPricer.Result legacy,
            NewPricingService.PricingResult next, Currency currency) {
        public Scenario {
            Objects.requireNonNull(legacy, "legacy must not be null");
            Objects.requireNonNull(next, "next must not be null");
            Objects.requireNonNull(currency, "currency must not be null");
        }
    }

    public record Summary(int total, Map<DiffType, Long> counts, BigDecimal mismatchRatePercent,
            BigDecimal monetaryDivergencePercent, BigDecimal maxAbsDelta, Currency currency,
            BigDecimal gatePercent, boolean gatePassed) {
        public Summary {
            counts = Map.copyOf(counts);
            Objects.requireNonNull(mismatchRatePercent, "mismatchRatePercent must not be null");
            Objects.requireNonNull(
                    monetaryDivergencePercent,
                    "monetaryDivergencePercent must not be null");
            Objects.requireNonNull(maxAbsDelta, "maxAbsDelta must not be null");
            Objects.requireNonNull(currency, "currency must not be null");
            Objects.requireNonNull(gatePercent, "gatePercent must not be null");
        }
    }

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final int REPORT_SCALE = 8;

    private final ShadowComparator comparator;

    public ShadowBatchRunner() {
        this(new ShadowComparator());
    }

    public ShadowBatchRunner(ShadowComparator comparator) {
        this.comparator = Objects.requireNonNull(comparator, "comparator must not be null");
    }

    public Summary run(List<Scenario> scenarios, BigDecimal gatePercent, PrintStream output) {
        Objects.requireNonNull(scenarios, "scenarios must not be null");
        Objects.requireNonNull(gatePercent, "gatePercent must not be null");
        Objects.requireNonNull(output, "output must not be null");
        if (gatePercent.signum() <= 0) {
            throw new IllegalArgumentException("gatePercent must be greater than zero.");
        }
        if (scenarios.isEmpty()) {
            throw new IllegalArgumentException("At least one scenario is required.");
        }

        Currency currency = scenarios.getFirst().currency();
        EnumMap<DiffType, Long> counts = emptyCounts();
        BigDecimal absoluteDeltaSum = BigDecimal.ZERO;
        BigDecimal legacyTotalSum = BigDecimal.ZERO;
        BigDecimal maxAbsDelta = BigDecimal.ZERO;

        for (Scenario scenario : scenarios) {
            if (!currency.equals(scenario.currency())) {
                throw new IllegalArgumentException(
                        "A batch must use one currency; group scenarios before aggregation.");
            }
            ShadowDiff diff = comparator.compare(scenario.legacy(), scenario.next());
            counts.compute(diff.type(), (ignored, count) -> count + 1);
            absoluteDeltaSum = absoluteDeltaSum.add(diff.absDelta());
            legacyTotalSum = legacyTotalSum.add(scenario.legacy().breakdown().finalTotal().abs());
            maxAbsDelta = maxAbsDelta.max(diff.absDelta());
        }

        long mismatchCount = scenarios.size() - counts.get(DiffType.MATCH);
        BigDecimal mismatchRate = percentage(mismatchCount, scenarios.size());
        BigDecimal monetaryDivergence = monetaryPercentage(absoluteDeltaSum, legacyTotalSum);
        boolean gatePassed =
                mismatchRate.compareTo(gatePercent) < 0
                        && monetaryDivergence.compareTo(gatePercent) < 0;
        Summary summary =
                new Summary(scenarios.size(), counts, mismatchRate, monetaryDivergence, maxAbsDelta,
                        currency, gatePercent, gatePassed);
        print(summary, output);
        return summary;
    }

    private EnumMap<DiffType, Long> emptyCounts() {
        EnumMap<DiffType, Long> counts = new EnumMap<>(DiffType.class);
        for (DiffType type : DiffType.values()) {
            counts.put(type, 0L);
        }
        return counts;
    }

    private BigDecimal percentage(long numerator, long denominator) {
        return BigDecimal.valueOf(numerator).multiply(ONE_HUNDRED)
                .divide(BigDecimal.valueOf(denominator), REPORT_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal monetaryPercentage(BigDecimal absoluteDeltaSum, BigDecimal legacyTotalSum) {
        if (legacyTotalSum.signum() == 0) {
            return absoluteDeltaSum.signum() == 0
                    ? BigDecimal.ZERO.setScale(REPORT_SCALE)
                    : ONE_HUNDRED.setScale(REPORT_SCALE);
        }
        return absoluteDeltaSum.multiply(ONE_HUNDRED)
                .divide(legacyTotalSum, REPORT_SCALE, RoundingMode.HALF_UP);
    }

    private void print(Summary summary, PrintStream output) {
        output.println("Shadow comparison scenarios: " + summary.total());
        for (DiffType type : DiffType.values()) {
            output.println(type + ": " + summary.counts().get(type));
        }
        output.println("Mismatch rate: " + summary.mismatchRatePercent().toPlainString() + "%");
        output.println(
                "Monetary divergence: " + summary.monetaryDivergencePercent().toPlainString()
                        + "%");
        output.println(
                "Maximum absolute delta: " + summary.maxAbsDelta().toPlainString() + " "
                        + summary.currency().getCurrencyCode());
        output.println(
                "Gate (<" + summary.gatePercent().toPlainString() + "% for both rates): "
                        + (summary.gatePassed() ? "PASS" : "FAIL"));
    }
}
