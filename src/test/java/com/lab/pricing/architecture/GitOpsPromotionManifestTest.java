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
        assertFalse(devData.containsKey("PRICING_DB_PASSWORD"));
        assertFalse(stageData.containsKey("PRICING_DB_PASSWORD"));
        assertImmutableTag(devOverlay);
        assertImmutableTag(stageOverlay);
    }

    @Test
    void devAutoSyncsWhileStageRequiresAnExplicitPromotion() throws IOException {
        Map<?, ?> devApplication = readYaml("k8s/argocd/application-dev.yaml");
        Map<?, ?> stageApplication = readYaml("k8s/argocd/application-stage.yaml");
        Map<?, ?> devSpec = asMap(devApplication.get("spec"));
        Map<?, ?> stageSpec = asMap(stageApplication.get("spec"));
        Map<?, ?> devSource = asMap(devSpec.get("source"));
        Map<?, ?> stageSource = asMap(stageSpec.get("source"));

        assertEquals("k8s/overlays/dev", devSource.get("path"));
        assertEquals("k8s/overlays/stage", stageSource.get("path"));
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
        assertTrue(
                workflow.contains(
                        "aws-actions/configure-aws-credentials@"
                                + "b47578312673ae6fa5b5096b330d9fbac3d116df"));
        assertTrue(
                workflow.contains(
                        "aws-actions/amazon-ecr-login@"
                                + "062b18b96a7aff071d4dc91bc00c4c1a7945b076"));
        assertTrue(workflow.contains("vars.AWS_ECR_PUSH_ROLE_ARN"));
        assertTrue(workflow.contains("GITHUB_SHA"));
        assertFalse(workflow.contains(":latest"));
    }

    private void assertImmutableTag(Map<?, ?> overlay) {
        List<?> images = (List<?>) overlay.get("images");
        String tag = asMap(images.getFirst()).get("newTag").toString();

        assertTrue(IMMUTABLE_IMAGE_TAG.matcher(tag).matches(), "Image tag must be a commit SHA.");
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
