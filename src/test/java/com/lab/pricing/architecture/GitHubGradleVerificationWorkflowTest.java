package com.lab.pricing.architecture;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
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

        assertTrue(workflow.contains("pull_request:"));
        assertTrue(workflow.contains("push:"));
        assertTrue(workflow.contains("branches: [main]"));
        assertTrue(workflow.contains("./gradlew --no-daemon clean check"));
        assertInstanceOf(Map.class, new Yaml().load(workflow));
    }

    @Test
    void runsWithJava21AndReadOnlyPermissionsAndUploadsReports() throws IOException {
        String workflow = readWorkflow();

        assertTrue(workflow.contains("java-version: '21'"));
        assertTrue(workflow.contains("permissions:"));
        assertTrue(workflow.contains("contents: read"));
        assertTrue(workflow.contains("actions/upload-artifact@"));
        assertTrue(workflow.contains("build/reports/tests/test/"));
        assertTrue(workflow.contains("build/reports/jacoco/test/"));
    }

    private String readWorkflow() throws IOException {
        return Files.readString(Path.of(".github/workflows/gradle-verify.yml"));
    }
}
