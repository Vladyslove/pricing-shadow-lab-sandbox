package com.lab.pricing.batch;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.PriceBreakdown;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;
import java.util.UUID;

public record PriceReconciliationCandidate(UUID id, long sourceVersion, String orderId,
        Bucket bucket, String currencyCode, PriceSide legacy, PriceSide next,
        boolean legacyInputAnomaly, String anomalyNote) {

    public PriceReconciliationCandidate {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(orderId, "orderId must not be null");
        Objects.requireNonNull(bucket, "bucket must not be null");
        Objects.requireNonNull(currencyCode, "currencyCode must not be null");
        Objects.requireNonNull(legacy, "legacy must not be null");
        Objects.requireNonNull(next, "next must not be null");
        if (sourceVersion < 1) {
            throw new IllegalArgumentException("sourceVersion must be positive.");
        }
        Currency.getInstance(currencyCode);
        if (legacyInputAnomaly && (anomalyNote == null || anomalyNote.isBlank())) {
            throw new IllegalArgumentException("Anomaly candidates require an explanatory note.");
        }
    }

    public record PriceSide(BigDecimal base, BigDecimal discount, BigDecimal tax, BigDecimal fxRate,
            BigDecimal finalTotal, RoundingMode roundingMode, String ruleVersion) {

        public PriceSide {
            Objects.requireNonNull(base, "base must not be null");
            Objects.requireNonNull(discount, "discount must not be null");
            Objects.requireNonNull(tax, "tax must not be null");
            Objects.requireNonNull(fxRate, "fxRate must not be null");
            Objects.requireNonNull(finalTotal, "finalTotal must not be null");
            Objects.requireNonNull(roundingMode, "roundingMode must not be null");
            Objects.requireNonNull(ruleVersion, "ruleVersion must not be null");
        }

        public PriceBreakdown toBreakdown() {
            return new PriceBreakdown(base, discount, tax, fxRate, finalTotal, roundingMode,
                    ruleVersion);
        }
    }
}
