package com.lab.pricing.architecture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class LocalObservabilityConfigurationTest {

    @Test
    void localStackKeepsServicesPrivateAndRemoteExportDisabled() throws IOException {
        Map<?, ?> compose = readYaml("observability/local-compose.yaml");
        Map<?, ?> services = asMap(compose.get("services"));

        assertTrue(
                services.keySet().containsAll(
                        List.of(
                                "postgres",
                                "pricing-shadow-lab",
                                "pricing-engine",
                                "prometheus",
                                "grafana")));
        assertLoopbackPort(services, "pricing-shadow-lab");
        assertLoopbackPort(services, "pricing-engine");
        assertLoopbackPort(services, "prometheus");
        assertLoopbackPort(services, "grafana");
        assertFalse(asMap(services.get("postgres")).containsKey("ports"));

        Map<?, ?> apiEnvironment =
                asMap(asMap(services.get("pricing-shadow-lab")).get("environment"));
        Map<?, ?> engineEnvironment =
                asMap(asMap(services.get("pricing-engine")).get("environment"));
        for (Map<?, ?> environment : List.of(apiEnvironment, engineEnvironment)) {
            assertEquals("false", environment.get("OTEL_METRICS_ENABLED"));
            assertFalse(environment.containsKey("GRAFANA_CLOUD_OTLP_AUTHORIZATION"));
        }
        assertEquals("false", apiEnvironment.get("OTEL_TRACING_ENABLED"));
    }

    @Test
    void prometheusAndGrafanaUseTheLocalServiceMetrics() throws IOException {
        Map<?, ?> prometheus = readYaml("observability/prometheus/local-prometheus.yml");
        List<?> jobs = (List<?>) prometheus.get("scrape_configs");

        assertTrue(jobs.stream().anyMatch(job -> scrapes(job, "pricing-shadow-lab:8080")));
        assertTrue(jobs.stream().anyMatch(job -> scrapes(job, "pricing-engine:8081")));

        Map<?, ?> datasource =
                readYaml("observability/grafana/provisioning/datasources/prometheus.yml");
        Map<?, ?> datasourceConfig = asMap(((List<?>) datasource.get("datasources")).getFirst());
        assertEquals("local-prometheus", datasourceConfig.get("uid"));
        assertEquals("http://prometheus:9090", datasourceConfig.get("url"));

        Map<?, ?> dashboard =
                readYaml("observability/grafana/dashboards/local-application-dashboard.json");
        assertEquals("local-application-metrics", dashboard.get("uid"));
        assertTrue(((List<?>) dashboard.get("panels")).size() >= 2);
    }

    private Map<?, ?> readYaml(String fileName) throws IOException {
        try (InputStream input = Files.newInputStream(Path.of(fileName))) {
            return asMap(new Yaml().load(input));
        }
    }

    private Map<?, ?> asMap(Object value) {
        assertInstanceOf(Map.class, value);
        return (Map<?, ?>) value;
    }

    private boolean scrapes(Object jobValue, String target) {
        Map<?, ?> job = asMap(jobValue);
        List<?> staticConfigs = (List<?>) job.get("static_configs");
        Map<?, ?> staticConfig = asMap(staticConfigs.getFirst());
        return ((List<?>) staticConfig.get("targets")).contains(target)
                && "/actuator/prometheus".equals(job.get("metrics_path"));
    }

    private void assertLoopbackPort(Map<?, ?> services, String serviceName) {
        Map<?, ?> service = asMap(services.get(serviceName));
        List<?> ports = (List<?>) service.get("ports");

        assertTrue(
                ports.stream().map(String.class::cast)
                        .allMatch(port -> port.startsWith("127.0.0.1:")));
    }
}
