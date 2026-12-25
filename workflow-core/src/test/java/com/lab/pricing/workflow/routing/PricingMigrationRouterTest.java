package com.lab.pricing.workflow.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lab.pricing.core.model.Bucket;
import org.junit.jupiter.api.Test;

class PricingMigrationRouterTest {

    @Test
    void routesAllModesAsConfigured() {
        PricingMigrationRouter router = new PricingMigrationRouter();
        router.configure(Bucket.TOURS, config(PricingMode.LEGACY_ONLY, 0));
        router.configure(Bucket.EXCURSIONS, config(PricingMode.SHADOW, 0));
        router.configure(Bucket.TICKETS, config(PricingMode.CANARY, 100));
        router.configure(Bucket.COOKING_CLASSES, config(PricingMode.NEW_ONLY, 0));

        assertEquals(PricingRoute.LEGACY, router.route("order-1", Bucket.TOURS).primaryRoute());
        assertFalse(router.route("order-1", Bucket.TOURS).runShadow());
        assertEquals(
                PricingRoute.LEGACY,
                router.route("order-1", Bucket.EXCURSIONS).primaryRoute());
        assertTrue(router.route("order-1", Bucket.EXCURSIONS).runShadow());
        assertEquals(PricingRoute.NEW, router.route("order-1", Bucket.TICKETS).primaryRoute());
        assertEquals(
                PricingRoute.NEW,
                router.route("order-1", Bucket.COOKING_CLASSES).primaryRoute());
    }

    @Test
    void canaryRoutingIsDeterministicAndRespectsPercentBoundaries() {
        PricingMigrationRouter router = new PricingMigrationRouter();
        router.configure(Bucket.TOURS, config(PricingMode.CANARY, 35));

        PricingRoute first = router.route("order-stable", Bucket.TOURS).primaryRoute();
        for (int attempt = 0; attempt < 20; attempt++) {
            assertEquals(first, router.route("order-stable", Bucket.TOURS).primaryRoute());
        }

        router.configure(Bucket.TOURS, config(PricingMode.CANARY, 0));
        assertEquals(
                PricingRoute.LEGACY,
                router.route("order-stable", Bucket.TOURS).primaryRoute());
        router.configure(Bucket.TOURS, config(PricingMode.CANARY, 100));
        assertEquals(PricingRoute.NEW, router.route("order-stable", Bucket.TOURS).primaryRoute());

        router.configure(Bucket.TOURS, config(PricingMode.CANARY, 50));
        String includedOrder = canaryOrderId(true, 50);
        String excludedOrder = canaryOrderId(false, 50);
        assertEquals(PricingRoute.NEW, router.route(includedOrder, Bucket.TOURS).primaryRoute());
        assertEquals(PricingRoute.LEGACY, router.route(excludedOrder, Bucket.TOURS).primaryRoute());
    }

    @Test
    void killSwitchImmediatelyReturnsEveryBucketToLegacy() {
        PricingMigrationRouter router = new PricingMigrationRouter();
        router.configure(Bucket.TOURS, config(PricingMode.NEW_ONLY, 0));
        assertEquals(PricingRoute.NEW, router.route("order-1", Bucket.TOURS).primaryRoute());

        router.setKillSwitch(true);

        PricingMigrationRouter.RouteDecision decision = router.route("order-1", Bucket.TOURS);
        assertEquals(PricingRoute.LEGACY, decision.primaryRoute());
        assertFalse(decision.runShadow());
        assertTrue(router.isKillSwitchEnabled());
    }

    @Test
    void unconfiguredBucketsDefaultToLegacy() {
        PricingMigrationRouter router = new PricingMigrationRouter();

        assertEquals(PricingRoute.LEGACY, router.route("order-1", Bucket.TICKETS).primaryRoute());
    }

    @Test
    void rejectsInvalidCanaryPercentagesAndOrderIds() {
        PricingMigrationRouter router = new PricingMigrationRouter();
        assertThrows(IllegalArgumentException.class, () -> config(PricingMode.CANARY, -1));
        assertThrows(IllegalArgumentException.class, () -> config(PricingMode.CANARY, 101));
        assertThrows(IllegalArgumentException.class, () -> router.route("", Bucket.TOURS));
        assertThrows(NullPointerException.class, () -> router.route(null, Bucket.TOURS));
    }

    @Test
    void rejectsNullRoutingValues() {
        PricingMigrationRouter router = new PricingMigrationRouter();
        PricingMigrationRouter.BucketConfiguration configuration =
                config(PricingMode.LEGACY_ONLY, 0);

        assertThrows(
                NullPointerException.class,
                () -> new PricingMigrationRouter.BucketConfiguration(null, 0));
        assertThrows(
                NullPointerException.class,
                () -> new PricingMigrationRouter.RouteDecision(null, PricingRoute.LEGACY, false));
        assertThrows(
                NullPointerException.class,
                () -> new PricingMigrationRouter.RouteDecision(PricingMode.LEGACY_ONLY, null,
                        false));
        assertThrows(NullPointerException.class, () -> router.configure(null, configuration));
        assertThrows(NullPointerException.class, () -> router.configure(Bucket.TOURS, null));
        assertThrows(NullPointerException.class, () -> router.route("order-1", null));
        assertThrows(
                NullPointerException.class,
                () -> router.route("order-1", Bucket.TOURS, null, false));
    }

    private static String canaryOrderId(boolean included, int percentage) {
        for (int index = 0; index < 10_000; index++) {
            String orderId = "canary-order-" + index;
            boolean candidateIsIncluded = Math.floorMod(orderId.hashCode(), 100) < percentage;
            if (candidateIsIncluded == included) {
                return orderId;
            }
        }
        throw new IllegalStateException("Could not find a deterministic canary test order.");
    }

    private static PricingMigrationRouter.BucketConfiguration config(
            PricingMode mode,
            int canaryPercentage) {
        return new PricingMigrationRouter.BucketConfiguration(mode, canaryPercentage);
    }
}
