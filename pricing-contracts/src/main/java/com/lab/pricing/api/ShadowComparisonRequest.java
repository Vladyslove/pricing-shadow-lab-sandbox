package com.lab.pricing.api;

import com.lab.pricing.core.model.PriceBreakdown;
import java.util.List;
import java.util.Objects;

public record ShadowComparisonRequest(PriceBreakdown legacy, PriceBreakdown next,
        List<String> legacyAnomalies) {

    public ShadowComparisonRequest {
        Objects.requireNonNull(legacy, "legacy must not be null");
        Objects.requireNonNull(next, "next must not be null");
        legacyAnomalies =
                List.copyOf(
                        Objects.requireNonNull(
                                legacyAnomalies,
                                "legacyAnomalies must not be null"));
    }
}
