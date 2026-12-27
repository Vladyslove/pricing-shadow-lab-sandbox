package com.lab.pricing.architecture;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class GitHubGradleVerificationWorkflowTest {

    @Test
    void verifiesPullRequestsAndMainPushesWithGradleCheck() throws IOException {
        String workflow = readWorkflow();
        int pushStart = workflow.indexOf("  push:");
        int permissionsStart = workflow.indexOf("\npermissions:", pushStart);

        assertTrue(workflow.contains("pull_request:"));
        assertTrue(workflow.contains("push:"));
        assertTrue(pushStart >= 0);
        assertTrue(permissionsStart > pushStart);
        assertTrue(workflow.substring(pushStart, permissionsStart).contains("branches: [main]"));
        assertTrue(workflow.contains("./gradlew --no-daemon clean check"));
        assertInstanceOf(Map.class, new Yaml().load(workflow));
    }

    @Test
    void runsWithJava21AndReadOnlyPermissionsAndUploadsReports() throws IOException {
        String workflow = readWorkflow();

        assertFalse(Files.exists(Path.of(".gitlab-ci.yml")));
        assertTrue(workflow.contains("java-version: '21'"));
        assertTrue(workflow.contains("permissions:"));
        assertTrue(workflow.contains("contents: read"));
        assertFalse(workflow.contains("id-token: write"));
        assertFalse(workflow.contains("actions: write"));
        assertTrue(workflow.contains("actions/upload-artifact@"));
        assertTrue(workflow.contains("build/reports/tests/test/"));
        assertTrue(workflow.contains("build/reports/jacoco/test/"));
    }

    private String readWorkflow() throws IOException {
        return Files.readString(Path.of(".github/workflows/gradle-verify.yml"));
    }
}
