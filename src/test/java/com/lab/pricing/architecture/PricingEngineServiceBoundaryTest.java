package com.lab.pricing.architecture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class PricingEngineServiceBoundaryTest {

    @Test
    void pricingEngineUsesCoreBehindAnIndependentBootableModule() throws IOException {
        String settings = readRequired("settings.gradle");
        String rootBuild = readRequired("build.gradle");
        String engineBuild = readRequired("pricing-engine-service/build.gradle");
        String dockerfile = readRequired("Dockerfile.pricing-engine");

        assertTrue(settings.contains("include 'pricing-contracts'"));
        assertTrue(settings.contains("include 'pricing-engine-service'"));
        assertTrue(rootBuild.contains("implementation project(':pricing-contracts')"));
        assertFalse(rootBuild.contains("implementation project(':pricing-core')"));
        assertTrue(rootBuild.contains("testImplementation project(':pricing-core')"));
        assertTrue(engineBuild.contains("implementation project(':pricing-core')"));
        assertTrue(engineBuild.contains("implementation project(':pricing-contracts')"));
        assertTrue(dockerfile.contains(":pricing-engine-service:bootJar"));
        assertTrue(dockerfile.contains("USER 10001:10001"));
    }

    @Test
    void restClientConfigurationDoesNotRequireABootBuilderBean() throws IOException {
        String configuration =
                readRequired(
                        "src/main/java/com/lab/pricing/persistence/"
                                + "PricingEngineClientConfiguration.java");

        assertTrue(configuration.contains("RestClient.builder()"));
        assertFalse(configuration.contains("RestClient.Builder builder"));
    }

    @Test
    void engineExposesPriceAndShadowOperationsOverInternalHttp() throws IOException {
        String controller =
                readRequired(
                        "pricing-engine-service/src/main/java/com/lab/pricing/engine/"
                                + "PricingEngineController.java");

        assertTrue(controller.contains("@PostMapping(\"/prices\")"));
        assertTrue(controller.contains("@PostMapping(\"/legacy-prices\")"));
        assertTrue(controller.contains("@PostMapping(\"/shadow-diffs\")"));
        assertTrue(controller.contains("@PostMapping(\"/shadow-comparisons\")"));
        assertTrue(controller.contains("NewPricingService"));
        assertTrue(controller.contains("ShadowComparator"));
    }

    @Test
    void persistenceApiCallsTheEngineBeforePersistingCalculationResults() throws IOException {
        String controller =
                readRequired(
                        "src/main/java/com/lab/pricing/persistence/"
                                + "PriceCalculationRestController.java");

        assertTrue(controller.contains("@PostMapping"));
        assertTrue(controller.contains("pricingEngineClient.calculate"));
        assertTrue(controller.contains("persistenceService.persist"));
    }

    @Test
    void reconciliationProcessorDelegatesShadowComparisonToTheEngine() throws IOException {
        String processor =
                readRequired(
                        "src/main/java/com/lab/pricing/batch/"
                                + "PriceReconciliationProcessor.java");

        assertTrue(processor.contains("PricingEngineClient"));
        assertTrue(processor.contains("compareBreakdowns"));
        assertFalse(processor.contains("ShadowComparator"));
    }

    @Test
    void localOverlayContainsTheIndependentEngineWorkload() throws IOException {
        Map<?, ?> overlay = readYaml("k8s/overlays/local/kustomization.yaml");
        List<?> resources = (List<?>) overlay.get("resources");
        Map<?, ?> engineOverlay = readYaml("k8s/overlays/local/engine/kustomization.yaml");
        List<?> images = (List<?>) engineOverlay.get("images");

        assertEquals(List.of("api", "engine"), resources);
        Map<?, ?> engineImage =
                images.stream().map(this::asMap)
                        .filter(image -> "pricing-engine".equals(image.get("name"))).findFirst()
                        .orElseThrow();
        assertEquals("4f-local", engineImage.get("newTag"));
    }

    @Test
    void engineDeploymentUsesHealthProbesResourcesAndPrivateService() throws IOException {
        Map<?, ?> deployment = readYaml("k8s/base/pricing-engine/pricing-engine-deployment.yaml");
        Map<?, ?> spec = asMap(deployment.get("spec"));
        Map<?, ?> template = asMap(spec.get("template"));
        Map<?, ?> podSpec = asMap(template.get("spec"));
        List<?> containers = (List<?>) podSpec.get("containers");
        Map<?, ?> engine = asMap(containers.getFirst());
        Map<?, ?> service = readYaml("k8s/base/pricing-engine/pricing-engine-service.yaml");

        assertEquals("pricing-engine", asMap(deployment.get("metadata")).get("name"));
        assertEquals("pricing-engine", engine.get("name"));
        assertTrue(engine.containsKey("livenessProbe"));
        assertTrue(engine.containsKey("readinessProbe"));
        assertTrue(asMap(engine.get("resources")).containsKey("requests"));
        assertEquals("Service", service.get("kind"));
        assertEquals("ClusterIP", asMap(service.get("spec")).get("type"));
    }

    @Test
    void imageWorkflowPublishesAnImmutableEngineImage() throws IOException {
        String workflow = readRequired(".github/workflows/publish-image.yml");

        assertTrue(workflow.contains("Dockerfile.pricing-engine"));
        assertTrue(workflow.contains("engine-sha-$GITHUB_SHA"));
        assertFalse(workflow.contains("engine-latest"));
    }

    private String readRequired(String fileName) throws IOException {
        Path path = Path.of(fileName);
        assertTrue(Files.isRegularFile(path), fileName + " must exist.");
        return Files.readString(path);
    }

    private Map<?, ?> readYaml(String fileName) throws IOException {
        return asMap(new Yaml().load(readRequired(fileName)));
    }

    private Map<?, ?> asMap(Object value) {
        assertInstanceOf(Map.class, value);
        return (Map<?, ?>) value;
    }
}
