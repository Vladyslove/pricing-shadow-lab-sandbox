package com.lab.pricing.core.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

public record PriceBreakdown(BigDecimal base, BigDecimal discount, BigDecimal tax,
        BigDecimal fxRate, BigDecimal finalTotal, RoundingMode mode, String ruleVersion) {

    public PriceBreakdown {
        Objects.requireNonNull(base, "base must not be null");
        Objects.requireNonNull(discount, "discount must not be null");
        Objects.requireNonNull(tax, "tax must not be null");
        Objects.requireNonNull(fxRate, "fxRate must not be null");
        Objects.requireNonNull(finalTotal, "finalTotal must not be null");
        Objects.requireNonNull(mode, "mode must not be null");
        Objects.requireNonNull(ruleVersion, "ruleVersion must not be null");
    }
}
