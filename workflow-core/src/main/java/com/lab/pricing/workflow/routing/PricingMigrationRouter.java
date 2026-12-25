package com.lab.pricing.workflow.routing;

import com.lab.pricing.core.model.Bucket;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;

public final class PricingMigrationRouter {

    public record BucketConfiguration(PricingMode mode, int canaryPercentage) {
        public BucketConfiguration {
            Objects.requireNonNull(mode, "mode must not be null");
            if (canaryPercentage < 0 || canaryPercentage > 100) {
                throw new IllegalArgumentException("canaryPercentage must be from 0 to 100.");
            }
        }
    }

    public record RouteDecision(PricingMode mode, PricingRoute primaryRoute, boolean runShadow) {
        public RouteDecision {
            Objects.requireNonNull(mode, "mode must not be null");
            Objects.requireNonNull(primaryRoute, "primaryRoute must not be null");
        }
    }

    private static final BucketConfiguration DEFAULT_CONFIGURATION =
            new BucketConfiguration(PricingMode.LEGACY_ONLY, 0);

    private final ConcurrentMap<Bucket, BucketConfiguration> configurations =
            new ConcurrentHashMap<>();
    private final AtomicBoolean killSwitch = new AtomicBoolean();

    public void configure(Bucket bucket, BucketConfiguration configuration) {
        configurations.put(
                Objects.requireNonNull(bucket, "bucket must not be null"),
                Objects.requireNonNull(configuration, "configuration must not be null"));
    }

    public void setKillSwitch(boolean enabled) {
        killSwitch.set(enabled);
    }

    public boolean isKillSwitchEnabled() {
        return killSwitch.get();
    }

    public RouteDecision route(String orderId, Bucket bucket) {
        Objects.requireNonNull(bucket, "bucket must not be null");
        BucketConfiguration configuration =
                configurations.getOrDefault(bucket, DEFAULT_CONFIGURATION);
        return route(orderId, bucket, configuration, killSwitch.get());
    }

    public RouteDecision route(
            String orderId,
            Bucket bucket,
            BucketConfiguration configuration,
            boolean killSwitchEnabled) {
        Objects.requireNonNull(orderId, "orderId must not be null");
        if (orderId.isBlank()) {
            throw new IllegalArgumentException("orderId must not be blank.");
        }
        Objects.requireNonNull(bucket, "bucket must not be null");
        Objects.requireNonNull(configuration, "configuration must not be null");

        if (killSwitchEnabled) {
            return new RouteDecision(configuration.mode(), PricingRoute.LEGACY, false);
        }

        return switch (configuration.mode()) {
            case LEGACY_ONLY -> new RouteDecision(configuration.mode(), PricingRoute.LEGACY, false);
            case SHADOW -> new RouteDecision(configuration.mode(), PricingRoute.LEGACY, true);
            case CANARY -> new RouteDecision(configuration.mode(),
                    isInCanary(orderId, configuration.canaryPercentage())
                            ? PricingRoute.NEW
                            : PricingRoute.LEGACY,
                    false);
            case NEW_ONLY -> new RouteDecision(configuration.mode(), PricingRoute.NEW, false);
        };
    }

    private boolean isInCanary(String orderId, int canaryPercentage) {
        if (canaryPercentage == 0) {
            return false;
        }
        if (canaryPercentage == 100) {
            return true;
        }
        int bucket = Math.floorMod(orderId.hashCode(), 100);
        return bucket < canaryPercentage;
    }
}
