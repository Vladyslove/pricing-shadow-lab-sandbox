package com.lab.pricing.api;

import com.lab.pricing.core.model.PriceAuditRecord;
import com.lab.pricing.core.model.PriceBreakdown;
import java.util.Objects;

public record PricingCalculationResult(PriceBreakdown breakdown, PriceAuditRecord auditRecord) {

    public PricingCalculationResult {
        Objects.requireNonNull(breakdown, "breakdown must not be null");
        Objects.requireNonNull(auditRecord, "auditRecord must not be null");
    }
}
