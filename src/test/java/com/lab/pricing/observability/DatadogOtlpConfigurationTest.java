package com.lab.pricing.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.Environment;

class DatadogOtlpConfigurationTest {

    private static final String TEST_API_KEY = "test-only-not-a-real-key";
    private static final String TRACE_ENDPOINT = "https://otlp-intake.datadoghq.eu:4318/v1/traces";
    private static final String METRICS_ENDPOINT = "https://otlp.datadoghq.eu/v1/metrics";

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer());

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
}
