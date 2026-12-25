package com.lab.pricing.persistence;

import com.lab.pricing.core.shadow.ShadowDiff;
import com.lab.pricing.workflow.routing.PricingMigrationRouter.RouteDecision;
import java.util.Objects;

public record PriceCalculationCommandResponse(PriceCalculationView calculation, RouteDecision route,
        ShadowDiff shadowDiff) {

    public PriceCalculationCommandResponse {
        Objects.requireNonNull(calculation, "calculation must not be null");
        Objects.requireNonNull(route, "route must not be null");
    }
}
