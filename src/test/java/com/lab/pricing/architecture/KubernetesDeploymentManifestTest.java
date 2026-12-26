package com.lab.pricing.architecture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class KubernetesDeploymentManifestTest {

    @Test
    void applicationDeploymentUsesHealthProbesResourcesAndSecretReferences() throws IOException {
        Map<?, ?> deployment = readYaml("k8s/base/application/pricing-shadow-lab-deployment.yaml");

        assertEquals("apps/v1", deployment.get("apiVersion"));
        assertEquals("Deployment", deployment.get("kind"));

        Map<?, ?> spec = asMap(deployment.get("spec"));
        Map<?, ?> template = asMap(spec.get("template"));
        Map<?, ?> podSpec = asMap(template.get("spec"));
        Map<?, ?> podSecurityContext = asMap(podSpec.get("securityContext"));
        assertTrue(Boolean.TRUE.equals(podSecurityContext.get("runAsNonRoot")));
        assertEquals(10001, podSecurityContext.get("runAsUser"));
        List<?> containers = (List<?>) podSpec.get("containers");
        Map<?, ?> application = asMap(containers.getFirst());

        Map<?, ?> livenessProbe = asMap(application.get("livenessProbe"));
        Map<?, ?> readinessProbe = asMap(application.get("readinessProbe"));
        assertEquals("/actuator/health/liveness", asMap(livenessProbe.get("httpGet")).get("path"));
        assertEquals(
                "/actuator/health/readiness",
                asMap(readinessProbe.get("httpGet")).get("path"));
        assertTrue(asMap(application.get("resources")).containsKey("limits"));
        Map<?, ?> containerSecurityContext = asMap(application.get("securityContext"));
        assertFalse(Boolean.TRUE.equals(containerSecurityContext.get("allowPrivilegeEscalation")));
        assertTrue(Boolean.TRUE.equals(containerSecurityContext.get("readOnlyRootFilesystem")));

        List<?> environment = (List<?>) application.get("env");
        assertTrue(environment.stream().anyMatch(this::referencesDatabaseSecret));
    }

    @Test
    void podAndApplicationContainerUseRestrictedSecurityContexts() throws IOException {
        Map<?, ?> deployment = readYaml("k8s/base/application/pricing-shadow-lab-deployment.yaml");
        Map<?, ?> spec = asMap(deployment.get("spec"));
        Map<?, ?> template = asMap(spec.get("template"));
        Map<?, ?> podSpec = asMap(template.get("spec"));
        List<?> containers = (List<?>) podSpec.get("containers");
        Map<?, ?> application = asMap(containers.getFirst());
        Map<?, ?> containerSecurity = asMap(application.get("securityContext"));
        Map<?, ?> capabilities = asMap(containerSecurity.get("capabilities"));

        assertTrue(Boolean.TRUE.equals(asMap(podSpec.get("securityContext")).get("runAsNonRoot")));
        assertFalse(Boolean.TRUE.equals(containerSecurity.get("allowPrivilegeEscalation")));
        assertTrue(Boolean.TRUE.equals(containerSecurity.get("readOnlyRootFilesystem")));
        assertEquals(List.of("ALL"), capabilities.get("drop"));
    }

    @Test
    void localServiceOverlaysUseSeparateBasesAndExplicitImageTags() throws IOException {
        Map<?, ?> aggregateOverlay = readYaml("k8s/overlays/local/kustomization.yaml");
        Map<?, ?> apiOverlay = readYaml("k8s/overlays/local/api/kustomization.yaml");
        Map<?, ?> engineOverlay = readYaml("k8s/overlays/local/engine/kustomization.yaml");

        assertEquals(List.of("api", "engine"), aggregateOverlay.get("resources"));
        assertEquals(List.of("../../../base"), apiOverlay.get("resources"));
        assertEquals(List.of("../../../base/pricing-engine"), engineOverlay.get("resources"));
        Map<?, ?> image = asMap(((List<?>) apiOverlay.get("images")).getFirst());
        assertEquals("pricing-shadow-lab", image.get("name"));
        assertEquals("4f-local", image.get("newTag"));
        Map<?, ?> engineImage = asMap(((List<?>) engineOverlay.get("images")).getFirst());
        assertEquals("pricing-engine", engineImage.get("name"));
        assertEquals("4f-local", engineImage.get("newTag"));
    }

    @Test
    void localConfigMapUsesOptionalTelemetryWithoutCredentials() throws IOException {
        Map<?, ?> configMap = readYaml("k8s/base/application/config-map.yaml");
        Map<?, ?> data = asMap(configMap.get("data"));

        assertEquals("false", data.get("OTEL_METRICS_ENABLED"));
        assertEquals("false", data.get("OTEL_TRACING_ENABLED"));
        assertEquals("0.0", data.get("OTEL_TRACING_SAMPLING_PROBABILITY"));
        assertEquals("pricing-shadow-lab", data.get("OTEL_SERVICE_NAME"));
        assertEquals("local", data.get("OTEL_DEPLOYMENT_ENVIRONMENT"));
        assertFalse(data.containsKey("DD_API_KEY"));
        assertFalse(data.containsKey("GRAFANA_CLOUD_OTLP_AUTHORIZATION"));
    }

    @Test
    void deploymentsReadGrafanaAuthorizationFromAnOptionalSecret() throws IOException {
        Map<?, ?> apiDeployment =
                readYaml("k8s/base/application/pricing-shadow-lab-deployment.yaml");
        Map<?, ?> engineDeployment =
                readYaml("k8s/base/pricing-engine/pricing-engine-deployment.yaml");
        Map<?, ?> apiPodSpec =
                asMap(asMap(asMap(apiDeployment.get("spec")).get("template")).get("spec"));
        Map<?, ?> enginePodSpec =
                asMap(asMap(asMap(engineDeployment.get("spec")).get("template")).get("spec"));
        List<?> apiContainers = (List<?>) apiPodSpec.get("containers");
        List<?> engineContainers = (List<?>) enginePodSpec.get("containers");
        Map<?, ?> engineContainer = asMap(engineContainers.getFirst());
        List<?> engineEnvFrom = (List<?>) engineContainer.get("envFrom");

        assertTrue(
                ((List<?>) asMap(apiContainers.getFirst()).get("env")).stream()
                        .anyMatch(this::referencesGrafanaAuthorization));
        assertTrue(
                ((List<?>) engineContainer.get("env")).stream()
                        .anyMatch(this::referencesGrafanaAuthorization));
        assertTrue(engineEnvFrom.stream().anyMatch(this::referencesEngineConfigMap));
    }

    @Test
    void containerImageUsesJavaRuntimeAndRunsAsNonRoot() throws IOException {
        String dockerfile = Files.readString(Path.of("Dockerfile"));

        assertTrue(dockerfile.contains("FROM eclipse-temurin:21-jre"));
        assertTrue(dockerfile.contains("USER 10001:10001"));
        assertTrue(dockerfile.contains("ENTRYPOINT [\"java\""));
        assertFalse(dockerfile.contains("DD_API_KEY"));
        assertFalse(dockerfile.contains("PRICING_DB_PASSWORD"));
    }

    @Test
    void bootJarStartsTheSpringPersistenceApplication() throws IOException {
        Path bootJar = Path.of("build/libs/pricing-shadow-lab-0.1.0.jar");

        try (JarFile jarFile = new JarFile(bootJar.toFile())) {
            String startClass = jarFile.getManifest().getMainAttributes().getValue("Start-Class");

            assertEquals("com.lab.pricing.persistence.PricingPersistenceApplication", startClass);
        }
    }

    @Test
    void localArgoApplicationsReconcileServiceOverlaysIndependently() throws IOException {
        Map<?, ?> application = readYaml("k8s/argocd/application.yaml");
        Map<?, ?> engineApplication = readYaml("k8s/argocd/application-engine.yaml");
        Map<?, ?> spec = asMap(application.get("spec"));
        Map<?, ?> engineSpec = asMap(engineApplication.get("spec"));
        Map<?, ?> source = asMap(spec.get("source"));
        Map<?, ?> engineSource = asMap(engineSpec.get("source"));
        Map<?, ?> syncPolicy = asMap(spec.get("syncPolicy"));
        Map<?, ?> engineSyncPolicy = asMap(engineSpec.get("syncPolicy"));

        assertEquals("k8s/overlays/local/api", source.get("path"));
        assertEquals("k8s/overlays/local/engine", engineSource.get("path"));
        assertEquals("main", source.get("targetRevision"));
        assertEquals("main", engineSource.get("targetRevision"));
        assertEquals(
                "https://github.com/Vladyslove/pricing-shadow-lab-sandbox.git",
                source.get("repoURL"));
        assertEquals(source.get("repoURL"), engineSource.get("repoURL"));
        assertTrue(asMap(syncPolicy.get("automated")).containsKey("prune"));
        assertTrue(asMap(syncPolicy.get("automated")).containsKey("selfHeal"));
        assertTrue(asMap(engineSyncPolicy.get("automated")).containsKey("prune"));
        assertTrue(asMap(engineSyncPolicy.get("automated")).containsKey("selfHeal"));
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

    private boolean referencesDatabaseSecret(Object value) {
        Map<?, ?> environmentEntry = asMap(value);
        if (!"PRICING_DB_PASSWORD".equals(environmentEntry.get("name"))) {
            return false;
        }
        Map<?, ?> valueFrom = asMap(environmentEntry.get("valueFrom"));
        Map<?, ?> secretKeyRef = asMap(valueFrom.get("secretKeyRef"));
        return "pricing-db-credentials".equals(secretKeyRef.get("name"));
    }

    private boolean referencesGrafanaAuthorization(Object value) {
        Map<?, ?> environmentEntry = asMap(value);
        if (!"GRAFANA_CLOUD_OTLP_AUTHORIZATION".equals(environmentEntry.get("name"))) {
            return false;
        }
        Map<?, ?> valueFrom = asMap(environmentEntry.get("valueFrom"));
        Map<?, ?> secretKeyRef = asMap(valueFrom.get("secretKeyRef"));

        return "grafana-cloud-otlp".equals(secretKeyRef.get("name"))
                && "authorization".equals(secretKeyRef.get("key"))
                && Boolean.TRUE.equals(secretKeyRef.get("optional"));
    }

    private boolean referencesEngineConfigMap(Object value) {
        Map<?, ?> environmentFrom = asMap(value);
        Map<?, ?> configMapRef = asMap(environmentFrom.get("configMapRef"));

        return "pricing-engine-config".equals(configMapRef.get("name"));
    }
}
