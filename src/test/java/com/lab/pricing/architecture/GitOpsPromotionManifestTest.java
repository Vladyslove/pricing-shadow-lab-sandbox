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
    private static final String PUBLISHED_IMAGE_TAG =
            "sha-1c7d79511318fbf3d29af22a59335ec90836c0e9";
    private static final String PUBLISHED_ENGINE_IMAGE_TAG =
            "engine-sha-1c7d79511318fbf3d29af22a59335ec90836c0e9";

    @Test
    void devAndStageUseSeparateProfilesAndImmutableImages() throws IOException {
        Map<?, ?> devOverlay = readYaml("k8s/overlays/dev/kustomization.yaml");
        Map<?, ?> stageOverlay = readYaml("k8s/overlays/stage/kustomization.yaml");
        Map<?, ?> devConfig = readYaml("k8s/overlays/dev/config-map.yaml");
        Map<?, ?> stageConfig = readYaml("k8s/overlays/stage/config-map.yaml");
        Map<?, ?> devData = asMap(devConfig.get("data"));
        Map<?, ?> stageData = asMap(stageConfig.get("data"));

        assertEquals("dev", devData.get("SPRING_PROFILES_ACTIVE"));
        assertEquals("stage", stageData.get("SPRING_PROFILES_ACTIVE"));
        assertEquals(
                "jdbc:postgresql://pricing-postgres:5432/pricing",
                devData.get("PRICING_DB_URL"));
        assertEquals(
                "jdbc:postgresql://pricing-postgres:5432/pricing",
                stageData.get("PRICING_DB_URL"));
        assertFalse(devData.containsKey("PRICING_DB_PASSWORD"));
        assertFalse(stageData.containsKey("PRICING_DB_PASSWORD"));
        assertPublishedImage(devOverlay);
        assertPublishedImage(stageOverlay);
        assertPublishedEngineImage(devOverlay);
        assertPublishedEngineImage(stageOverlay);
        assertImmutableTag(devOverlay);
        assertImmutableTag(stageOverlay);
        assertImmutableEngineTag(devOverlay);
        assertImmutableEngineTag(stageOverlay);
    }

    @Test
    void environmentsUsePostgresAndPersistentEbsStorage() throws IOException {
        Map<?, ?> devOverlay = readYaml("k8s/overlays/dev/kustomization.yaml");
        Map<?, ?> stageOverlay = readYaml("k8s/overlays/stage/kustomization.yaml");
        List<?> devResources = (List<?>) devOverlay.get("resources");
        List<?> stageResources = (List<?>) stageOverlay.get("resources");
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

        assertTrue(devResources.contains("../../base/postgres"));
        assertTrue(stageResources.contains("../../base/postgres"));
        assertTrue(devResources.contains("../../base/pricing-engine"));
        assertTrue(stageResources.contains("../../base/pricing-engine"));
        assertFalse(devResources.contains("external-secret.yaml"));
        assertFalse(stageResources.contains("external-secret.yaml"));
        assertFalse(postgresVolume.containsKey("emptyDir"));
        assertEquals(1, asMap(((List<?>) devOverlay.get("replicas")).getFirst()).get("count"));
        assertEquals(1, asMap(((List<?>) stageOverlay.get("replicas")).getFirst()).get("count"));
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
        Map<?, ?> clusterApplication = readYaml("k8s/argocd/application-cluster.yaml");
        Map<?, ?> devSpec = asMap(devApplication.get("spec"));
        Map<?, ?> stageSpec = asMap(stageApplication.get("spec"));
        Map<?, ?> clusterSpec = asMap(clusterApplication.get("spec"));
        Map<?, ?> devSource = asMap(devSpec.get("source"));
        Map<?, ?> stageSource = asMap(stageSpec.get("source"));
        Map<?, ?> clusterSource = asMap(clusterSpec.get("source"));

        assertEquals("k8s/overlays/dev", devSource.get("path"));
        assertEquals("k8s/overlays/stage", stageSource.get("path"));
        assertEquals("k8s/cluster", clusterSource.get("path"));
        assertEquals("main", clusterSource.get("targetRevision"));
        assertEquals(
                "https://github.com/Vladyslove/pricing-shadow-lab-sandbox.git",
                asMap(clusterSource).get("repoURL"));
        assertTrue(
                asMap(asMap(devSpec.get("syncPolicy")).get("automated")).containsKey("selfHeal"));
        assertFalse(asMap(stageSpec.get("syncPolicy")).containsKey("automated"));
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
