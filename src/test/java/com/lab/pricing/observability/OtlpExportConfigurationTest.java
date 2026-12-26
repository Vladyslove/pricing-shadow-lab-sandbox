package com.lab.pricing.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.Environment;

class OtlpExportConfigurationTest {

    private static final String TEST_API_KEY = "test-only-not-a-real-key";
    private static final String TRACE_ENDPOINT = "https://otlp-intake.datadoghq.eu:4318/v1/traces";
    private static final String METRICS_ENDPOINT = "https://otlp.datadoghq.eu/v1/metrics";
    private static final String LOCAL_TRACE_ENDPOINT = "http://otel-collector:4318/v1/traces";
    private static final String LOCAL_METRICS_ENDPOINT = "http://otel-collector:4318/v1/metrics";
    private static final String GRAFANA_ENDPOINT =
            "https://otlp-gateway-test.grafana.net/otlp/v1/metrics";
    private static final String GRAFANA_AUTHORIZATION = "Basic test-only-not-a-real-token";

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer());

    @Test
    void keepsGenericOtlpEndpointsWithoutProviderSpecificHeaders() {
        contextRunner
                .withPropertyValues(
                        "DD_API_KEY=" + TEST_API_KEY,
                        "OTEL_EXPORTER_OTLP_TRACES_ENDPOINT=" + LOCAL_TRACE_ENDPOINT,
                        "OTEL_EXPORTER_OTLP_METRICS_ENDPOINT=" + LOCAL_METRICS_ENDPOINT)
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    Environment environment = context.getEnvironment();

                    assertNull(
                            environment.getProperty(
                                    "management.opentelemetry.tracing.export.otlp.headers."
                                            + "dd-api-key"));
                    assertNull(
                            environment.getProperty(
                                    "management.otlp.metrics.export.headers.dd-api-key"));
                    assertEquals(
                            LOCAL_TRACE_ENDPOINT,
                            environment.getProperty(
                                    "management.opentelemetry.tracing.export.otlp.endpoint"));
                    assertEquals(
                            LOCAL_METRICS_ENDPOINT,
                            environment.getProperty("management.otlp.metrics.export.url"));
                });
    }

    @Test
    void mapsExternalDatadogCredentialsAndEndpointsIntoBothOtlpExporters() {
        contextRunner.withPropertyValues(
                "DD_API_KEY=" + TEST_API_KEY,
                "OTEL_EXPORTER_OTLP_TRACES_ENDPOINT=" + TRACE_ENDPOINT,
                "OTEL_EXPORTER_OTLP_METRICS_ENDPOINT=" + METRICS_ENDPOINT).run(context -> {
                    assertNull(context.getStartupFailure());
                    Environment environment = context.getEnvironment();

                    assertEquals(
                            TRACE_ENDPOINT,
                            environment.getProperty(
                                    "management.opentelemetry.tracing.export.otlp.endpoint"));
                    assertEquals(
                            METRICS_ENDPOINT,
                            environment.getProperty("management.otlp.metrics.export.url"));
                    assertEquals(
                            TEST_API_KEY,
                            environment.getProperty(
                                    "management.opentelemetry.tracing.export.otlp.headers."
                                            + "dd-api-key"));
                    assertEquals(
                            TEST_API_KEY,
                            environment.getProperty(
                                    "management.otlp.metrics.export.headers.dd-api-key"));
                });
    }

    @Test
    void mapsGrafanaCloudMetricsEndpointAndAuthorizationWithoutEnablingTracing() {
        contextRunner.withPropertyValues(
                "OTEL_METRICS_ENABLED=true",
                "OTEL_EXPORTER_OTLP_METRICS_ENDPOINT=" + GRAFANA_ENDPOINT,
                "GRAFANA_CLOUD_OTLP_AUTHORIZATION=" + GRAFANA_AUTHORIZATION,
                "OTEL_SERVICE_NAME=pricing-shadow-lab",
                "OTEL_DEPLOYMENT_ENVIRONMENT=dev").run(context -> {
                    assertNull(context.getStartupFailure());
                    Environment environment = context.getEnvironment();

                    assertEquals(
                            "true",
                            environment.getProperty("management.otlp.metrics.export.enabled"));
                    assertEquals(
                            GRAFANA_ENDPOINT,
                            environment.getProperty("management.otlp.metrics.export.url"));
                    assertEquals(
                            GRAFANA_AUTHORIZATION,
                            environment.getProperty(
                                    "management.otlp.metrics.export.headers.authorization"));
                    assertEquals(
                            "pricing-shadow-lab",
                            environment.getProperty("management.metrics.tags.application"));
                    assertEquals(
                            "dev",
                            environment.getProperty("management.metrics.tags.environment"));
                    assertEquals(
                            "false",
                            environment.getProperty(
                                    "management.opentelemetry.tracing.export.otlp.enabled"));
                });
    }
}
