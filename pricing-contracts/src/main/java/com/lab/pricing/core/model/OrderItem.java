package com.lab.pricing.core.model;

import java.util.Objects;

public record OrderItem(String sku, Money unitPrice, int qty, boolean taxable) {

    public OrderItem {
        Objects.requireNonNull(sku, "sku must not be null");
        if (sku.isBlank()) {
            throw new IllegalArgumentException("sku must not be blank");
        }
        Objects.requireNonNull(unitPrice, "unitPrice must not be null");
        if (qty <= 0) {
            throw new IllegalArgumentException("qty must be greater than zero");
        }
    }
}
