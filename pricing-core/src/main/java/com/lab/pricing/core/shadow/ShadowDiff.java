package com.lab.pricing.core.shadow;

import com.lab.pricing.core.model.PriceBreakdown;
import java.math.BigDecimal;
import java.util.Objects;

public record ShadowDiff(DiffType type, BigDecimal absDelta, BigDecimal relDelta,
        PriceBreakdown legacy, PriceBreakdown next, String note) {

    public ShadowDiff {
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(absDelta, "absDelta must not be null");
        Objects.requireNonNull(relDelta, "relDelta must not be null");
        Objects.requireNonNull(legacy, "legacy must not be null");
        Objects.requireNonNull(next, "next must not be null");
        Objects.requireNonNull(note, "note must not be null");
        if (absDelta.signum() < 0) {
            throw new IllegalArgumentException("absDelta must not be negative");
        }
        if (relDelta.signum() < 0) {
            throw new IllegalArgumentException("relDelta must not be negative");
        }
    }
}
