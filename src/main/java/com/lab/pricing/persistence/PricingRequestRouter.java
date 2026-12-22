package com.lab.pricing.persistence;

import com.lab.pricing.core.migration.PricingMigrationRouter;
import com.lab.pricing.core.model.Bucket;

public interface PricingRequestRouter {

    PricingMigrationRouter.RouteDecision route(String orderId, Bucket bucket);
}
