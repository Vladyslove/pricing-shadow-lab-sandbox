package com.lab.pricing.core.shadow;

import com.lab.pricing.core.model.FxQuote;
import com.lab.pricing.core.model.PriceBreakdown;
import com.lab.pricing.core.pricing.LegacyInventoryPricer;
import com.lab.pricing.core.pricing.NewPricingService;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class ShadowComparator {

    private static final BigDecimal ROUNDING_THRESHOLD = new BigDecimal("0.0001");

    public ShadowDiff compare(
            LegacyInventoryPricer.Result legacy,
            NewPricingService.PricingResult next) {
        Objects.requireNonNull(legacy, "legacy must not be null");
        Objects.requireNonNull(next, "next must not be null");

        return compareBreakdowns(
                legacy.breakdown(),
                next.breakdown(),
                legacy.anomalies(),
                legacy.fxQuoteUsed(),
                next.auditRecord().fxQuote());
    }

    public ShadowDiff compareBreakdowns(
            PriceBreakdown legacy,
            PriceBreakdown next,
            List<String> legacyAnomalies) {
        return compareBreakdowns(legacy, next, legacyAnomalies, null, null);
    }

    private ShadowDiff compareBreakdowns(
            PriceBreakdown legacyBreakdown,
            PriceBreakdown nextBreakdown,
            List<String> legacyAnomalies,
            FxQuote legacyQuote,
            FxQuote nextQuote) {
        Objects.requireNonNull(legacyBreakdown, "legacyBreakdown must not be null");
        Objects.requireNonNull(nextBreakdown, "nextBreakdown must not be null");
        Objects.requireNonNull(legacyAnomalies, "legacyAnomalies must not be null");
        BigDecimal legacyTotal = legacyBreakdown.finalTotal();
        BigDecimal nextTotal = nextBreakdown.finalTotal();
        BigDecimal absDelta = legacyTotal.subtract(nextTotal).abs();
        BigDecimal relDelta = relativeDelta(absDelta, legacyTotal);

        if (legacyTotal.compareTo(nextTotal) == 0) {
            return diff(
                    DiffType.MATCH,
                    absDelta,
                    relDelta,
                    legacyBreakdown,
                    nextBreakdown,
                    matchNote(legacyBreakdown, nextBreakdown));
        }
        if (!legacyAnomalies.isEmpty()) {
            return diff(
                    DiffType.DATA_DIRTINESS,
                    absDelta,
                    relDelta,
                    legacyBreakdown,
                    nextBreakdown,
                    "Legacy input anomaly: " + String.join("; ", legacyAnomalies));
        }
        if (fxDiffers(legacyBreakdown, nextBreakdown, legacyQuote, nextQuote)) {
            return diff(
                    DiffType.FX_SKEW,
                    absDelta,
                    relDelta,
                    legacyBreakdown,
                    nextBreakdown,
                    "FX rate or quote timestamp differs.");
        }
        if (legacyTotal.signum() == 0 && nextTotal.signum() != 0) {
            return diff(
                    DiffType.LOGIC_BUG,
                    absDelta,
                    relDelta,
                    legacyBreakdown,
                    nextBreakdown,
                    "Legacy total is zero while the new total is non-zero.");
        }
        if (relDelta.compareTo(ROUNDING_THRESHOLD) < 0
                && legacyBreakdown.mode() != nextBreakdown.mode()) {
            return diff(
                    DiffType.ROUNDING_DIFF,
                    absDelta,
                    relDelta,
                    legacyBreakdown,
                    nextBreakdown,
                    "Small relative difference with different rounding modes.");
        }
        return diff(
                DiffType.LOGIC_BUG,
                absDelta,
                relDelta,
                legacyBreakdown,
                nextBreakdown,
                "Price breakdown differs beyond the recognized data, FX, or rounding cases.");
    }

    private ShadowDiff diff(
            DiffType type,
            BigDecimal absDelta,
            BigDecimal relDelta,
            PriceBreakdown legacy,
            PriceBreakdown next,
            String note) {
        return new ShadowDiff(type, absDelta, relDelta, legacy, next, note);
    }

    private BigDecimal relativeDelta(BigDecimal absDelta, BigDecimal legacyTotal) {
        if (legacyTotal.signum() == 0) {
            return absDelta.signum() == 0 ? BigDecimal.ZERO : BigDecimal.ONE;
        }
        return absDelta.divide(legacyTotal.abs(), MathContext.DECIMAL128);
    }

    private boolean fxDiffers(
            PriceBreakdown legacy,
            PriceBreakdown next,
            FxQuote legacyQuote,
            FxQuote nextQuote) {
        if (legacy.fxRate().compareTo(next.fxRate()) != 0) {
            return true;
        }
        if (legacyQuote == null || nextQuote == null) {
            return legacyQuote != nextQuote;
        }
        return !legacyQuote.from().equals(nextQuote.from())
                || !legacyQuote.to().equals(nextQuote.to())
                || legacyQuote.rate().compareTo(nextQuote.rate()) != 0
                || legacyQuote.spread().compareTo(nextQuote.spread()) != 0
                || !sameQuoteTime(legacyQuote.asOf(), nextQuote.asOf());
    }

    private boolean sameQuoteTime(Instant left, Instant right) {
        return left.equals(right);
    }

    private String matchNote(PriceBreakdown legacy, PriceBreakdown next) {
        List<String> differences = new ArrayList<>();
        if (legacy.base().compareTo(next.base()) != 0) {
            differences.add("base");
        }
        if (legacy.discount().compareTo(next.discount()) != 0) {
            differences.add("discount");
        }
        if (legacy.tax().compareTo(next.tax()) != 0) {
            differences.add("tax");
        }
        if (legacy.fxRate().compareTo(next.fxRate()) != 0) {
            differences.add("FX rate");
        }
        if (legacy.mode() != next.mode()) {
            differences.add("rounding mode");
        }
        if (!legacy.ruleVersion().equals(next.ruleVersion())) {
            differences.add("rule version");
        }
        if (differences.isEmpty()) {
            return "Final total and structured breakdown match.";
        }
        return "Final totals match; structured fields differ: " + String.join(", ", differences);
    }
}
