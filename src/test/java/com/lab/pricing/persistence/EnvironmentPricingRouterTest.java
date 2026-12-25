package com.lab.pricing.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.workflow.routing.PricingMode;
import com.lab.pricing.workflow.routing.PricingRoute;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

class EnvironmentPricingRouterTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer())
                    .withUserConfiguration(TestApplication.class);

    @Test
    void profileConfigurationIsReadAtStartupAndChangesAfterRestart() {
        contextRunner.withPropertyValues("spring.profiles.active=dev").run(context -> {
            assertNull(context.getStartupFailure());
            EnvironmentBackedPricingRouter router =
                    context.getBean(EnvironmentBackedPricingRouter.class);

            var decision = router.route("dev-order", Bucket.TOURS);
            assertEquals(PricingMode.SHADOW, decision.mode());
            assertEquals(PricingRoute.LEGACY, decision.primaryRoute());
            assertTrue(decision.runShadow());

            ConfigurableEnvironment environment =
                    (ConfigurableEnvironment) context.getEnvironment();
            environment.getPropertySources().addFirst(
                    new MapPropertySource("simulated-config-update",
                            Map.of("pricing.routing.buckets.TOURS.mode", "NEW_ONLY")));

            assertEquals(PricingMode.SHADOW, router.route("dev-order", Bucket.TOURS).mode());
        });

        contextRunner.withPropertyValues("spring.profiles.active=stage").run(context -> {
            assertNull(context.getStartupFailure());
            EnvironmentBackedPricingRouter router =
                    context.getBean(EnvironmentBackedPricingRouter.class);
            int canaryPercentage =
                    context.getBean(PricingRoutingProperties.class).getBuckets().get(Bucket.TOURS)
                            .getCanaryPercentage();
            String canaryOrder = orderInCanary(canaryPercentage);

            var decision = router.route(canaryOrder, Bucket.TOURS);
            assertEquals(PricingMode.CANARY, decision.mode());
            assertEquals(PricingRoute.NEW, decision.primaryRoute());
        });
    }

    private String orderInCanary(int canaryPercentage) {
        return IntStream.range(0, 10_000).mapToObj(index -> "stage-order-" + index)
                .filter(orderId -> Math.floorMod(orderId.hashCode(), 100) < canaryPercentage)
                .findFirst().orElseThrow();
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration(
            exclude = {
                    DataSourceAutoConfiguration.class,
                    FlywayAutoConfiguration.class,
                    HibernateJpaAutoConfiguration.class})
    @EnableConfigurationProperties(PricingRoutingProperties.class)
    @Import({PricingRoutingConfiguration.class, EnvironmentBackedPricingRouter.class})
    static class TestApplication {
    }
}
