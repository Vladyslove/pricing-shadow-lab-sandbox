package com.lab.pricing.core.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.Objects;

public record FxQuote(Currency from, Currency to, BigDecimal rate, Instant asOf,
        BigDecimal spread) {

    public FxQuote {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        Objects.requireNonNull(rate, "rate must not be null");
        Objects.requireNonNull(asOf, "asOf must not be null");
        Objects.requireNonNull(spread, "spread must not be null");
        if (rate.signum() <= 0) {
            throw new IllegalArgumentException("rate must be greater than zero");
        }
        if (spread.signum() < 0) {
            throw new IllegalArgumentException("spread must not be negative");
        }
    }
}
