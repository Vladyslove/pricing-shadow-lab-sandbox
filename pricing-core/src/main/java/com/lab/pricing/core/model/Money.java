package com.lab.pricing.core.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

public record Money(BigDecimal amount, Currency currency) {

    public Money {
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        int fractionDigits = currency.getDefaultFractionDigits();
        if (fractionDigits < 0) {
            throw new IllegalArgumentException("Currency must define fraction digits");
        }
        amount = amount.setScale(fractionDigits, RoundingMode.HALF_EVEN);
    }

    public Money(BigDecimal amount, Currency currency, RoundingMode roundingMode) {
        this(normalize(amount, currency, roundingMode), currency);
    }

    private static BigDecimal normalize(
            BigDecimal amount,
            Currency currency,
            RoundingMode roundingMode) {
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        Objects.requireNonNull(roundingMode, "roundingMode must not be null");
        int fractionDigits = currency.getDefaultFractionDigits();
        if (fractionDigits < 0) {
            throw new IllegalArgumentException("Currency must define fraction digits");
        }
        return amount.setScale(fractionDigits, roundingMode);
    }
}
