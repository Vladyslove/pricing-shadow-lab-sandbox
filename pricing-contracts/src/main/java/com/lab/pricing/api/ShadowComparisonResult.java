package com.lab.pricing.api;

import com.lab.pricing.core.shadow.ShadowDiff;
import java.util.Objects;

public record ShadowComparisonResult(PricingCalculationResult legacy, PricingCalculationResult next,
        ShadowDiff diff) {

    public ShadowComparisonResult {
        Objects.requireNonNull(legacy, "legacy must not be null");
        Objects.requireNonNull(next, "next must not be null");
        Objects.requireNonNull(diff, "diff must not be null");
    }
}
