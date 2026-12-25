package com.lab.pricing.persistence;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.workflow.routing.PricingMigrationRouter;
import com.lab.pricing.workflow.routing.PricingMigrationRouter.BucketConfiguration;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "pricing.routing", name = "source", havingValue = "environment")
public class EnvironmentBackedPricingRouter implements PricingRequestRouter {

    private final PricingRoutingProperties properties;
    private final PricingMigrationRouter routingPolicy;

    public EnvironmentBackedPricingRouter(PricingRoutingProperties properties,
            PricingMigrationRouter routingPolicy) {
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.routingPolicy =
                Objects.requireNonNull(routingPolicy, "routingPolicy must not be null");
    }

    @Override
    public PricingMigrationRouter.RouteDecision route(String orderId, Bucket bucket) {
        Objects.requireNonNull(bucket, "bucket must not be null");
        Objects.requireNonNull(orderId, "orderId must not be null");
        if (orderId.isBlank()) {
            throw new IllegalArgumentException("orderId must not be blank.");
        }

        PricingRoutingProperties.BucketSettings settings = properties.getBuckets().get(bucket);
        if (settings == null) {
            throw new IllegalStateException(
                    "Missing environment routing configuration for bucket " + bucket + ".");
        }

        BucketConfiguration configuration =
                new BucketConfiguration(settings.getMode(), settings.getCanaryPercentage());
        return routingPolicy
                .route(orderId, bucket, configuration, properties.isKillSwitchEnabled());
    }
}
