package com.lab.pricing.observability;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.opentelemetry.api.OpenTelemetry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;

@SpringBootTest(
        classes = OtlpTracingConfigurationTest.TestApplication.class,
        properties = {
                "management.opentelemetry.tracing.export.otlp.endpoint="
                        + "http://localhost:4318/v1/traces",
                "management.tracing.sampling.probability=0.0"})
@AutoConfigureTracing
class OtlpTracingConfigurationTest {

    private static final String OTLP_ENDPOINT = "http://localhost:4318/v1/traces";

    @Autowired
    private ApplicationContext applicationContext;
    @Autowired
    private Environment environment;

    @Test
    void createsOpenTelemetryWhenAnOtlpEndpointIsConfigured() {
        assertEquals("pricing-shadow-lab", environment.getProperty("spring.application.name"));
        assertEquals(
                OTLP_ENDPOINT,
                environment.getProperty("management.opentelemetry.tracing.export.otlp.endpoint"));
        assertEquals(
                "false",
                environment.getProperty("management.opentelemetry.tracing.export.otlp.enabled"));
        assertEquals("false", environment.getProperty("management.otlp.metrics.export.enabled"));
        assertNotNull(applicationContext.getBean(OpenTelemetry.class));
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration(
            exclude = {
                    DataSourceAutoConfiguration.class,
                    FlywayAutoConfiguration.class,
                    HibernateJpaAutoConfiguration.class})
    static class TestApplication {
    }
}
