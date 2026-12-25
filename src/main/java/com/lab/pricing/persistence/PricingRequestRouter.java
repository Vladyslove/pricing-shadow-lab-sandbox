package com.lab.pricing.persistence;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.workflow.routing.PricingMigrationRouter;

public interface PricingRequestRouter {

    PricingMigrationRouter.RouteDecision route(String orderId, Bucket bucket);
}
