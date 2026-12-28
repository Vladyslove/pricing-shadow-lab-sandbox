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
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class GitOpsPromotionManifestTest {

    private static final Pattern IMMUTABLE_IMAGE_TAG = Pattern.compile("sha-[0-9a-f]{40}");
    private static final Pattern IMMUTABLE_ENGINE_IMAGE_TAG =
            Pattern.compile("engine-sha-[0-9a-f]{40}");
    private static final String ECR_REPOSITORY =
            "780462501942.dkr.ecr.eu-north-1.amazonaws.com/pricing-lab/pricing-shadow-lab";
    private static final String MIGRATION_ECR_REPOSITORY =
            "521605044204.dkr.ecr.eu-north-1.amazonaws.com/pricing-lab/pricing-shadow-lab";
    private static final String PUBLISHED_IMAGE_TAG =
            "sha-2d73abc4462e47abc83103bc4344507ffb5f5fc0";
    private static final String PUBLISHED_ENGINE_IMAGE_TAG =
            "engine-sha-2d73abc4462e47abc83103bc4344507ffb5f5fc0";

    @Test
    void devAndStageUseSeparateProfilesAndImmutableImages() throws IOException {
        Map<?, ?> devApiOverlay = readYaml("k8s/overlays/dev/api/kustomization.yaml");
        Map<?, ?> devEngineOverlay = readYaml("k8s/overlays/dev/engine/kustomization.yaml");
        Map<?, ?> stageApiOverlay = readYaml("k8s/overlays/stage/api/kustomization.yaml");
        Map<?, ?> stageEngineOverlay = readYaml("k8s/overlays/stage/engine/kustomization.yaml");
        Map<?, ?> devConfig = readYaml("k8s/overlays/dev/api/config-map.yaml");
        Map<?, ?> stageConfig = readYaml("k8s/overlays/stage/api/config-map.yaml");
        Map<?, ?> devData = asMap(devConfig.get("data"));
        Map<?, ?> stageData = asMap(stageConfig.get("data"));

        assertEquals("dev", devData.get("SPRING_PROFILES_ACTIVE"));
        assertEquals("stage", stageData.get("SPRING_PROFILES_ACTIVE"));
        assertEquals("pricing-shadow-lab", devData.get("OTEL_SERVICE_NAME"));
        assertEquals("pricing-shadow-lab", stageData.get("OTEL_SERVICE_NAME"));
        assertEquals("dev", devData.get("OTEL_DEPLOYMENT_ENVIRONMENT"));
        assertEquals("stage", stageData.get("OTEL_DEPLOYMENT_ENVIRONMENT"));
        assertEquals("0.0", devData.get("OTEL_TRACING_SAMPLING_PROBABILITY"));
        assertEquals("0.0", stageData.get("OTEL_TRACING_SAMPLING_PROBABILITY"));
        assertEquals(
                "jdbc:postgresql://pricing-postgres:5432/pricing",
                devData.get("PRICING_DB_URL"));
        assertEquals(
                "jdbc:postgresql://pricing-postgres:5432/pricing",
                stageData.get("PRICING_DB_URL"));
        assertFalse(devData.containsKey("PRICING_DB_PASSWORD"));
        assertFalse(stageData.containsKey("PRICING_DB_PASSWORD"));
        assertEquals("false", devData.get("OTEL_METRICS_ENABLED"));
        assertEquals("false", stageData.get("OTEL_METRICS_ENABLED"));
        assertEquals("false", devData.get("OTEL_TRACING_ENABLED"));
        assertEquals("false", stageData.get("OTEL_TRACING_ENABLED"));
        assertFalse(devData.containsKey("GRAFANA_CLOUD_OTLP_AUTHORIZATION"));
        assertFalse(stageData.containsKey("GRAFANA_CLOUD_OTLP_AUTHORIZATION"));
        assertPublishedImage(devApiOverlay);
        assertPublishedImage(stageApiOverlay);
        assertPublishedEngineImage(devEngineOverlay);
        assertPublishedEngineImage(stageEngineOverlay);
        assertImmutableTag(devApiOverlay);
        assertImmutableTag(stageApiOverlay);
        assertImmutableEngineTag(devEngineOverlay);
        assertImmutableEngineTag(stageEngineOverlay);
    }

    @Test
    void migrationOverlaysTargetTheNewAccountWithoutChangingActiveApplications()
            throws IOException {
        Map<?, ?> devMigration =
                readYaml("k8s/overlays/migration-521605044204/dev/kustomization.yaml");
        Map<?, ?> stageMigration =
                readYaml("k8s/overlays/migration-521605044204/stage/kustomization.yaml");
        Map<?, ?> devApi = readYaml("k8s/overlays/dev/api/kustomization.yaml");
        Map<?, ?> devEngine = readYaml("k8s/overlays/dev/engine/kustomization.yaml");
        Map<?, ?> stageApi = readYaml("k8s/overlays/stage/api/kustomization.yaml");
        Map<?, ?> stageEngine = readYaml("k8s/overlays/stage/engine/kustomization.yaml");
        Map<?, ?> devApplication = readYaml("k8s/argocd/application-dev.yaml");
        Map<?, ?> stageApplication = readYaml("k8s/argocd/application-stage.yaml");

        assertEquals(List.of("../../dev"), devMigration.get("resources"));
        assertEquals(List.of("../../stage"), stageMigration.get("resources"));
        assertMigrationImages(devMigration, devApi, devEngine);
        assertMigrationImages(stageMigration, stageApi, stageEngine);
        assertEquals(
                "k8s/overlays/dev/api",
                asMap(asMap(devApplication.get("spec")).get("source")).get("path"));
        assertEquals(
                "k8s/overlays/stage/api",
                asMap(asMap(stageApplication.get("spec")).get("source")).get("path"));
    }

    private void assertMigrationImages(
            Map<?, ?> overlay,
            Map<?, ?> activeApiOverlay,
            Map<?, ?> activeEngineOverlay) {
        List<?> images = (List<?>) overlay.get("images");
        Map<?, ?> image = asMap(images.getFirst());

        assertEquals(1, images.size());
        assertEquals(activeImageRepository(activeApiOverlay), image.get("name"));
        assertEquals(activeImageRepository(activeEngineOverlay), image.get("name"));
        assertEquals(MIGRATION_ECR_REPOSITORY, image.get("newName"));
        assertFalse(image.containsKey("newTag"));
    }

    private String activeImageRepository(Map<?, ?> overlay) {
        List<?> images = (List<?>) overlay.get("images");
        return asMap(images.getFirst()).get("newName").toString();
    }

    @Test
    void environmentRootOverlaysAggregateSeparateServiceOverlays() throws IOException {
        Map<?, ?> devOverlay = readYaml("k8s/overlays/dev/kustomization.yaml");
        Map<?, ?> stageOverlay = readYaml("k8s/overlays/stage/kustomization.yaml");

        assertEquals(List.of("api", "engine"), devOverlay.get("resources"));
        assertEquals(List.of("api", "engine"), stageOverlay.get("resources"));
    }

    @Test
    void engineMetricsConfigUsesBoundedEnvironmentTagsAndStaysDisabled() throws IOException {
        Map<?, ?> baseConfig = readYaml("k8s/base/pricing-engine/config-map.yaml");
        Map<?, ?> devConfig = readYaml("k8s/overlays/dev/engine/config-map.yaml");
        Map<?, ?> stageConfig = readYaml("k8s/overlays/stage/engine/config-map.yaml");
        Map<?, ?> baseData = asMap(baseConfig.get("data"));
        Map<?, ?> devData = asMap(devConfig.get("data"));
        Map<?, ?> stageData = asMap(stageConfig.get("data"));

        assertEquals("pricing-engine", baseData.get("OTEL_SERVICE_NAME"));
        assertEquals("local", baseData.get("OTEL_DEPLOYMENT_ENVIRONMENT"));
        assertEquals("false", baseData.get("OTEL_METRICS_ENABLED"));
        assertEquals("dev", devData.get("OTEL_DEPLOYMENT_ENVIRONMENT"));
        assertEquals("stage", stageData.get("OTEL_DEPLOYMENT_ENVIRONMENT"));
        assertFalse(baseData.containsKey("GRAFANA_CLOUD_OTLP_AUTHORIZATION"));
        assertFalse(devData.containsKey("GRAFANA_CLOUD_OTLP_AUTHORIZATION"));
        assertFalse(stageData.containsKey("GRAFANA_CLOUD_OTLP_AUTHORIZATION"));
    }

    @Test
    void serviceOverlaysOwnIndependentResourcesAndEnvironmentsSharePostgres() throws IOException {
        Map<?, ?> devApiOverlay = readYaml("k8s/overlays/dev/api/kustomization.yaml");
        Map<?, ?> devEngineOverlay = readYaml("k8s/overlays/dev/engine/kustomization.yaml");
        Map<?, ?> stageApiOverlay = readYaml("k8s/overlays/stage/api/kustomization.yaml");
        Map<?, ?> stageEngineOverlay = readYaml("k8s/overlays/stage/engine/kustomization.yaml");
        List<?> devApiResources = (List<?>) devApiOverlay.get("resources");
        List<?> devEngineResources = (List<?>) devEngineOverlay.get("resources");
        List<?> stageApiResources = (List<?>) stageApiOverlay.get("resources");
        List<?> stageEngineResources = (List<?>) stageEngineOverlay.get("resources");
        Map<?, ?> postgres = readYaml("k8s/base/postgres/pricing-postgres.yaml");
        Map<?, ?> postgresSpec = asMap(postgres.get("spec"));
        Map<?, ?> podSpec = asMap(asMap(postgresSpec.get("template")).get("spec"));
        List<?> volumes = (List<?>) podSpec.get("volumes");
        Map<?, ?> postgresVolume = asMap(volumes.getFirst());
        Map<?, ?> claimRef = asMap(postgresVolume.get("persistentVolumeClaim"));
        Map<?, ?> claim = readYaml("k8s/base/postgres/pricing-postgres-pvc.yaml");
        Map<?, ?> claimSpec = asMap(claim.get("spec"));
        Map<?, ?> requests = asMap(asMap(claimSpec.get("resources")).get("requests"));
        Map<?, ?> storageClass = readYaml("k8s/cluster/storage-class.yaml");

        assertTrue(devApiResources.contains("../../../base/application"));
        assertTrue(devApiResources.contains("../../../base/postgres"));
        assertTrue(devApiResources.contains("namespace.yaml"));
        assertFalse(devApiResources.contains("../../../base/pricing-engine"));
        assertTrue(devEngineResources.contains("../../../base/pricing-engine"));
        assertFalse(devEngineResources.contains("../../../base/application"));
        assertFalse(devEngineResources.contains("../../../base/postgres"));
        assertTrue(stageApiResources.contains("../../../base/application"));
        assertTrue(stageApiResources.contains("../../../base/postgres"));
        assertTrue(stageApiResources.contains("namespace.yaml"));
        assertFalse(stageApiResources.contains("../../../base/pricing-engine"));
        assertTrue(stageEngineResources.contains("../../../base/pricing-engine"));
        assertFalse(stageEngineResources.contains("../../../base/application"));
        assertFalse(stageEngineResources.contains("../../../base/postgres"));
        assertFalse(devApiResources.contains("external-secret.yaml"));
        assertFalse(stageApiResources.contains("external-secret.yaml"));
        assertFalse(postgresVolume.containsKey("emptyDir"));
        assertEquals(1, asMap(((List<?>) devApiOverlay.get("replicas")).getFirst()).get("count"));
        assertEquals(1, asMap(((List<?>) stageApiOverlay.get("replicas")).getFirst()).get("count"));
        assertEquals("pricing-postgres-data", claimRef.get("claimName"));
        assertEquals("5Gi", requests.get("storage"));
        assertEquals("gp3", claimSpec.get("storageClassName"));
        assertEquals("ebs.csi.aws.com", storageClass.get("provisioner"));
        assertEquals("gp3", asMap(storageClass.get("parameters")).get("type"));
        assertEquals("WaitForFirstConsumer", storageClass.get("volumeBindingMode"));
    }

    @Test
    void devAutoSyncsWhileStageRequiresAnExplicitPromotion() throws IOException {
        Map<?, ?> devApplication = readYaml("k8s/argocd/application-dev.yaml");
        Map<?, ?> stageApplication = readYaml("k8s/argocd/application-stage.yaml");
        Map<?, ?> devEngineApplication = readYaml("k8s/argocd/application-engine-dev.yaml");
        Map<?, ?> stageEngineApplication = readYaml("k8s/argocd/application-engine-stage.yaml");
        Map<?, ?> clusterApplication = readYaml("k8s/argocd/application-cluster.yaml");
        Map<?, ?> devSpec = asMap(devApplication.get("spec"));
        Map<?, ?> stageSpec = asMap(stageApplication.get("spec"));
        Map<?, ?> devEngineSpec = asMap(devEngineApplication.get("spec"));
        Map<?, ?> stageEngineSpec = asMap(stageEngineApplication.get("spec"));
        Map<?, ?> clusterSpec = asMap(clusterApplication.get("spec"));
        Map<?, ?> devSource = asMap(devSpec.get("source"));
        Map<?, ?> stageSource = asMap(stageSpec.get("source"));
        Map<?, ?> devEngineSource = asMap(devEngineSpec.get("source"));
        Map<?, ?> stageEngineSource = asMap(stageEngineSpec.get("source"));
        Map<?, ?> clusterSource = asMap(clusterSpec.get("source"));
        Map<?, ?> devEngineMetadata = asMap(devEngineApplication.get("metadata"));
        Map<?, ?> stageEngineMetadata = asMap(stageEngineApplication.get("metadata"));
        Map<?, ?> devDestination = asMap(devSpec.get("destination"));
        Map<?, ?> devEngineDestination = asMap(devEngineSpec.get("destination"));
        Map<?, ?> stageDestination = asMap(stageSpec.get("destination"));
        Map<?, ?> stageEngineDestination = asMap(stageEngineSpec.get("destination"));
        List<?> devEngineSyncOptions =
                (List<?>) asMap(devEngineSpec.get("syncPolicy")).get("syncOptions");
        List<?> stageEngineSyncOptions =
                (List<?>) asMap(stageEngineSpec.get("syncPolicy")).get("syncOptions");

        assertEquals("k8s/overlays/dev/api", devSource.get("path"));
        assertEquals("k8s/overlays/stage/api", stageSource.get("path"));
        assertEquals("k8s/overlays/dev/engine", devEngineSource.get("path"));
        assertEquals("k8s/overlays/stage/engine", stageEngineSource.get("path"));
        assertEquals("pricing-lab-services", devSpec.get("project"));
        assertEquals("pricing-lab-services", stageSpec.get("project"));
        assertEquals("pricing-lab-services", devEngineSpec.get("project"));
        assertEquals("pricing-lab-services", stageEngineSpec.get("project"));
        assertEquals("default", clusterSpec.get("project"));
        assertEquals("pricing-engine-dev", devEngineMetadata.get("name"));
        assertEquals("pricing-engine-stage", stageEngineMetadata.get("name"));
        assertEquals(devDestination.get("namespace"), devEngineDestination.get("namespace"));
        assertEquals(stageDestination.get("namespace"), stageEngineDestination.get("namespace"));
        assertEquals(List.of("CreateNamespace=true"), devEngineSyncOptions);
        assertEquals(List.of("CreateNamespace=true"), stageEngineSyncOptions);
        assertEquals("k8s/cluster", clusterSource.get("path"));
        assertEquals("main", clusterSource.get("targetRevision"));
        assertEquals(
                "https://github.com/Vladyslove/pricing-shadow-lab-sandbox.git",
                asMap(clusterSource).get("repoURL"));
        assertTrue(
                asMap(asMap(devSpec.get("syncPolicy")).get("automated")).containsKey("selfHeal"));
        assertTrue(
                asMap(asMap(devEngineSpec.get("syncPolicy")).get("automated"))
                        .containsKey("selfHeal"));
        assertFalse(asMap(stageSpec.get("syncPolicy")).containsKey("automated"));
        assertFalse(asMap(stageEngineSpec.get("syncPolicy")).containsKey("automated"));
    }

    @Test
    void serviceAppProjectRestrictsSourcesDestinationsAndClusterResources() throws IOException {
        Map<?, ?> project = readYaml("k8s/cluster/pricing-lab-services-project.yaml");
        Map<?, ?> metadata = asMap(project.get("metadata"));
        Map<?, ?> spec = asMap(project.get("spec"));
        List<?> sourceRepos = (List<?>) spec.get("sourceRepos");
        List<?> destinations = (List<?>) spec.get("destinations");
        List<?> clusterWhitelist = (List<?>) spec.get("clusterResourceWhitelist");
        List<?> namespaceWhitelist = (List<?>) spec.get("namespaceResourceWhitelist");

        assertEquals("pricing-lab-services", metadata.get("name"));
        assertEquals("argocd", metadata.get("namespace"));
        assertEquals(
                List.of("https://github.com/Vladyslove/pricing-shadow-lab-sandbox.git"),
                sourceRepos);
        assertEquals(2, destinations.size());
        assertDestination(destinations.getFirst(), "pricing-dev");
        assertDestination(destinations.get(1), "pricing-stage");
        assertEquals(1, clusterWhitelist.size());
        assertEquals("", asMap(clusterWhitelist.getFirst()).get("group"));
        assertEquals("Namespace", asMap(clusterWhitelist.getFirst()).get("kind"));
        assertEquals(4, namespaceWhitelist.size());
        assertTrue(allowsResource(namespaceWhitelist, "", "ConfigMap"));
        assertTrue(allowsResource(namespaceWhitelist, "", "Service"));
        assertTrue(allowsResource(namespaceWhitelist, "", "PersistentVolumeClaim"));
        assertTrue(allowsResource(namespaceWhitelist, "apps", "Deployment"));
    }

    @Test
    void clusterOverlayInstallsTheServiceAppProject() throws IOException {
        Map<?, ?> clusterOverlay = readYaml("k8s/cluster/kustomization.yaml");
        List<?> resources = (List<?>) clusterOverlay.get("resources");

        assertTrue(resources.contains("pricing-lab-services-project.yaml"));
    }

    private void assertDestination(Object value, String namespace) {
        Map<?, ?> destination = asMap(value);

        assertEquals("https://kubernetes.default.svc", destination.get("server"));
        assertEquals(namespace, destination.get("namespace"));
    }

    private boolean allowsResource(List<?> whitelist, String group, String kind) {
        return whitelist.stream().map(this::asMap).anyMatch(
                resource -> group.equals(resource.get("group"))
                        && kind.equals(resource.get("kind")));
    }

    @Test
    void externalSecretsReferenceEnvironmentSpecificRemoteKeys() throws IOException {
        Map<?, ?> devSecret = readYaml("k8s/overlays/dev/external-secret.yaml");
        Map<?, ?> stageSecret = readYaml("k8s/overlays/stage/external-secret.yaml");
        Map<?, ?> devSpec = asMap(devSecret.get("spec"));
        Map<?, ?> stageSpec = asMap(stageSecret.get("spec"));
        List<?> devData = (List<?>) devSpec.get("data");
        List<?> stageData = (List<?>) stageSpec.get("data");

        assertEquals("pricing-db-credentials", asMap(devSpec.get("target")).get("name"));
        assertEquals("pricing-db-credentials", asMap(stageSpec.get("target")).get("name"));
        assertEquals("pricing-lab/dev/database", remoteKey(devData.getFirst()));
        assertEquals("pricing-lab/stage/database", remoteKey(stageData.getFirst()));
        assertFalse(devSecret.containsKey("data"));
        assertFalse(stageSecret.containsKey("data"));
    }

    @Test
    void imagePublishingUsesMainBranchOidcAndCommitShaTags() throws IOException {
        String workflow = Files.readString(Path.of(".github/workflows/publish-image.yml"));

        assertTrue(workflow.contains("branches: [main]"));
        assertTrue(workflow.contains("id-token: write"));
        assertTrue(workflow.contains("uses: aws-actions/configure-aws-credentials@"));
        assertTrue(workflow.contains("b47578312673ae6fa5b5096b330d9fbac3d116df"));
        assertTrue(
                workflow.contains(
                        "aws-actions/amazon-ecr-login@"
                                + "062b18b96a7aff071d4dc91bc00c4c1a7945b076"));
        assertTrue(workflow.contains("vars.AWS_ECR_PUSH_ROLE_ARN"));
        assertTrue(workflow.contains(":sha-$GITHUB_SHA"));
        assertTrue(workflow.contains("Dockerfile.pricing-engine"));
        assertTrue(workflow.contains(":engine-sha-$GITHUB_SHA"));
        assertFalse(workflow.contains(":latest"));
    }

    private void assertImmutableTag(Map<?, ?> overlay) {
        List<?> images = (List<?>) overlay.get("images");
        String tag = asMap(images.getFirst()).get("newTag").toString();

        assertTrue(IMMUTABLE_IMAGE_TAG.matcher(tag).matches(), "Image tag must be a commit SHA.");
    }

    private void assertPublishedImage(Map<?, ?> overlay) {
        Map<?, ?> image = asMap(((List<?>) overlay.get("images")).getFirst());

        assertEquals(ECR_REPOSITORY, image.get("newName"));
        assertEquals(PUBLISHED_IMAGE_TAG, image.get("newTag"));
    }

    private void assertPublishedEngineImage(Map<?, ?> overlay) {
        Map<?, ?> image = engineImage(overlay);

        assertEquals(ECR_REPOSITORY, image.get("newName"));
        assertEquals(PUBLISHED_ENGINE_IMAGE_TAG, image.get("newTag"));
    }

    private void assertImmutableEngineTag(Map<?, ?> overlay) {
        String tag = engineImage(overlay).get("newTag").toString();

        assertTrue(
                IMMUTABLE_ENGINE_IMAGE_TAG.matcher(tag).matches(),
                "Engine image tag must be a commit SHA.");
    }

    private Map<?, ?> engineImage(Map<?, ?> overlay) {
        List<?> images = (List<?>) overlay.get("images");
        return images.stream().map(this::asMap)
                .filter(image -> "pricing-engine".equals(image.get("name"))).findFirst()
                .orElseThrow();
    }

    private String remoteKey(Object entry) {
        return asMap(asMap(entry).get("remoteRef")).get("key").toString();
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
}
