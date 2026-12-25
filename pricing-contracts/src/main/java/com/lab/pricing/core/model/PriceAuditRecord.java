package com.lab.pricing.core.model;

import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record PriceAuditRecord(String orderId, String ruleVersion, OrderContext inputs,
        FxQuote fxQuote, List<String> appliedAdjustments, TaxMode taxMode,
        RoundingMode roundingMode, RoundingContract roundingContract, Money finalTotal,
        Instant calculatedAt) {

    public PriceAuditRecord {
        Objects.requireNonNull(orderId, "orderId must not be null");
        Objects.requireNonNull(ruleVersion, "ruleVersion must not be null");
        Objects.requireNonNull(inputs, "inputs must not be null");
        appliedAdjustments =
                List.copyOf(
                        Objects.requireNonNull(
                                appliedAdjustments,
                                "appliedAdjustments must not be null"));
        Objects.requireNonNull(taxMode, "taxMode must not be null");
        Objects.requireNonNull(roundingMode, "roundingMode must not be null");
        Objects.requireNonNull(roundingContract, "roundingContract must not be null");
        Objects.requireNonNull(finalTotal, "finalTotal must not be null");
        Objects.requireNonNull(calculatedAt, "calculatedAt must not be null");
        if (!orderId.equals(inputs.orderId())) {
            throw new IllegalArgumentException("orderId must match inputs.orderId");
        }
        if (!Objects.equals(fxQuote, inputs.fxQuote())) {
            throw new IllegalArgumentException("fxQuote must match inputs.fxQuote");
        }
    }
}
