package com.lab.pricing.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.Environment;

class GrafanaCloudMetricsConfigurationTest {

    private static final String OTLP_ENDPOINT =
            "https://otlp-gateway-test.grafana.net/otlp/v1/metrics";
    private static final String AUTHORIZATION = "Basic test-only-not-a-real-token";

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer());

    @Test
    void leavesEngineMetricsExportDisabledWithoutExplicitOptIn() {
        contextRunner.run(context -> {
            assertNull(context.getStartupFailure());
            assertEquals(
                    "false",
                    context.getEnvironment().getProperty("management.otlp.metrics.export.enabled"));
        });
    }

    @Test
    void mapsGrafanaCloudMetricsConfigurationWhenExplicitlyEnabled() {
        contextRunner.withPropertyValues(
                "OTEL_METRICS_ENABLED=true",
                "OTEL_EXPORTER_OTLP_METRICS_ENDPOINT=" + OTLP_ENDPOINT,
                "GRAFANA_CLOUD_OTLP_AUTHORIZATION=" + AUTHORIZATION,
                "OTEL_DEPLOYMENT_ENVIRONMENT=stage").run(context -> {
                    assertNull(context.getStartupFailure());
                    Environment environment = context.getEnvironment();

                    assertEquals(
                            "pricing-engine",
                            environment.getProperty("spring.application.name"));
                    assertEquals(
                            "health,metrics,prometheus",
                            environment.getProperty("management.endpoints.web.exposure.include"));
                    assertEquals(
                            "true",
                            environment.getProperty("management.otlp.metrics.export.enabled"));
                    assertEquals(
                            OTLP_ENDPOINT,
                            environment.getProperty("management.otlp.metrics.export.url"));
                    assertEquals(
                            AUTHORIZATION,
                            environment.getProperty(
                                    "management.otlp.metrics.export.headers.authorization"));
                    assertEquals(
                            "stage",
                            environment.getProperty("management.metrics.tags.environment"));
                });
    }
}
