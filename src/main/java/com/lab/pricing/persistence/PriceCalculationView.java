package com.lab.pricing.persistence;

import java.util.Objects;

public record PriceCalculationView(String id, String orderId, String bucket, MoneyValue base,
        MoneyValue discount, MoneyValue tax, String fxRate, MoneyValue finalTotal, String taxMode,
        String roundingMode, String roundingContract, String ruleVersion, String calculatedAt) {

    public PriceCalculationView {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(orderId, "orderId must not be null");
        Objects.requireNonNull(bucket, "bucket must not be null");
        Objects.requireNonNull(base, "base must not be null");
        Objects.requireNonNull(discount, "discount must not be null");
        Objects.requireNonNull(tax, "tax must not be null");
        Objects.requireNonNull(fxRate, "fxRate must not be null");
        Objects.requireNonNull(finalTotal, "finalTotal must not be null");
        Objects.requireNonNull(taxMode, "taxMode must not be null");
        Objects.requireNonNull(roundingMode, "roundingMode must not be null");
        Objects.requireNonNull(roundingContract, "roundingContract must not be null");
        Objects.requireNonNull(ruleVersion, "ruleVersion must not be null");
        Objects.requireNonNull(calculatedAt, "calculatedAt must not be null");
    }

    public record MoneyValue(String amount, String currency) {

        public MoneyValue {
            Objects.requireNonNull(amount, "amount must not be null");
            Objects.requireNonNull(currency, "currency must not be null");
        }
    }
}
