package com.lab.pricing.persistence;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.workflow.routing.PricingMigrationRouter.RouteDecision;
import java.util.Objects;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pricing-routing")
public class PricingRoutingRestController {

    private final PricingRequestRouter pricingRouter;

    public PricingRoutingRestController(PricingRequestRouter pricingRouter) {
        this.pricingRouter =
                Objects.requireNonNull(pricingRouter, "pricingRouter must not be null");
    }

    @GetMapping("/{bucket}/{orderId}")
    public RouteDecision route(
            @PathVariable("bucket") Bucket bucket,
            @PathVariable("orderId") String orderId) {
        return pricingRouter.route(orderId, bucket);
    }
}
