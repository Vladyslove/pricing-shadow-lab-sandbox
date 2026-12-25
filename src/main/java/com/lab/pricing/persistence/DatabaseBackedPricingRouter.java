package com.lab.pricing.persistence;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.workflow.routing.PricingMigrationRouter;
import com.lab.pricing.workflow.routing.PricingMigrationRouter.BucketConfiguration;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(
        prefix = "pricing.routing",
        name = "source",
        havingValue = "database",
        matchIfMissing = true)
public class DatabaseBackedPricingRouter implements PricingRequestRouter {

    private static final short SETTINGS_ID = 1;

    private final PricingBucketConfigurationRepository bucketConfigurationRepository;
    private final PricingRuntimeSettingsRepository runtimeSettingsRepository;
    private final PricingMigrationRouter routingPolicy;
    private final ObservationRegistry observationRegistry;

    public DatabaseBackedPricingRouter(
            PricingBucketConfigurationRepository bucketConfigurationRepository,
            PricingRuntimeSettingsRepository runtimeSettingsRepository,
            PricingMigrationRouter routingPolicy, ObservationRegistry observationRegistry) {
        this.bucketConfigurationRepository =
                Objects.requireNonNull(
                        bucketConfigurationRepository,
                        "bucketConfigurationRepository must not be null");
        this.runtimeSettingsRepository =
                Objects.requireNonNull(
                        runtimeSettingsRepository,
                        "runtimeSettingsRepository must not be null");
        this.routingPolicy =
                Objects.requireNonNull(routingPolicy, "routingPolicy must not be null");
        this.observationRegistry =
                Objects.requireNonNull(observationRegistry, "observationRegistry must not be null");
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public PricingMigrationRouter.RouteDecision route(String orderId, Bucket bucket) {
        Objects.requireNonNull(bucket, "bucket must not be null");
        Objects.requireNonNull(orderId, "orderId must not be null");
        if (orderId.isBlank()) {
            throw new IllegalArgumentException("orderId must not be blank.");
        }

        return Observation.createNotStarted("pricing.routing", observationRegistry)
                .lowCardinalityKeyValue("bucket", bucket.name())
                .observe(() -> resolveRoute(orderId, bucket));
    }

    private PricingMigrationRouter.RouteDecision resolveRoute(String orderId, Bucket bucket) {
        PricingBucketConfigurationEntity storedConfiguration =
                bucketConfigurationRepository.findById(bucket.name()).orElseThrow(
                        () -> new IllegalStateException(
                                "Missing runtime configuration for bucket " + bucket + "."));
        PricingRuntimeSettingsEntity storedSettings =
                runtimeSettingsRepository.findById(SETTINGS_ID).orElseThrow(
                        () -> new IllegalStateException("Missing runtime pricing settings."));
        BucketConfiguration configuration =
                new BucketConfiguration(storedConfiguration.getMode(),
                        storedConfiguration.getCanaryPercentage());

        return routingPolicy
                .route(orderId, bucket, configuration, storedSettings.isKillSwitchEnabled());
    }
}
