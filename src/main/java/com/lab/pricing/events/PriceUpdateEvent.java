package com.lab.pricing.events;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Currency;
import java.util.Objects;

public record PriceUpdateEvent(String eventId, String sku, BigDecimal amount, String currencyCode,
        long version, Instant occurredAt) {

    public PriceUpdateEvent {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(sku, "sku must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currencyCode, "currencyCode must not be null");
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        if (eventId.isBlank()) {
            throw new IllegalArgumentException("eventId must not be blank.");
        }
        if (sku.isBlank()) {
            throw new IllegalArgumentException("sku must not be blank.");
        }
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("amount must not be negative.");
        }
        if (version < 0) {
            throw new IllegalArgumentException("version must not be negative.");
        }
        Currency currency = Currency.getInstance(currencyCode);
        int scale = currency.getDefaultFractionDigits();
        if (scale < 0) {
            throw new IllegalArgumentException("Currency must define fraction digits.");
        }
        try {
            amount = amount.setScale(Math.min(scale, 4), RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(
                    "amount exceeds the currency precision or NUMERIC(19,4) storage scale.",
                    exception);
        }
    }
}
