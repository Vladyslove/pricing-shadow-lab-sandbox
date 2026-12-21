package com.lab.pricing.core.model;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import java.util.Objects;

public record OrderContext(String orderId, Bucket bucket, List<OrderItem> items,
        BigDecimal promoPct, Money fixedDiscount, BigDecimal vatRate, boolean taxInclusive,
        FxQuote fxQuote, Currency targetCurrency) {

    public OrderContext {
        Objects.requireNonNull(orderId, "orderId must not be null");
        if (orderId.isBlank()) {
            throw new IllegalArgumentException("orderId must not be blank");
        }
        Objects.requireNonNull(bucket, "bucket must not be null");
        items = List.copyOf(Objects.requireNonNull(items, "items must not be null"));
        Objects.requireNonNull(vatRate, "vatRate must not be null");
        Objects.requireNonNull(targetCurrency, "targetCurrency must not be null");
    }
}
