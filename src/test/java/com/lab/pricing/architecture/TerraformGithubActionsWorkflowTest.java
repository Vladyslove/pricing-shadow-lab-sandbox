package com.lab.pricing.architecture;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class TerraformGithubActionsWorkflowTest {

    @Test
    void pullRequestsValidateTerraformWithoutApplying() throws IOException {
        String workflow = readWorkflow();

        assertTrue(workflow.contains("pull_request:"));
        assertTrue(workflow.contains("terraform fmt -check -recursive"));
        assertTrue(workflow.contains("terraform validate"));
        assertTrue(workflow.contains("terraform test"));
        assertFalse(workflow.contains("terraform apply"));
    }

    @Test
    void manualMainRunShowsPlanBeforeApprovedApply() throws IOException {
        String workflow = readWorkflow();

        assertTrue(workflow.contains("workflow_dispatch:"));
        assertTrue(workflow.contains("terraform plan"));
        assertTrue(workflow.contains("terraform show -no-color"));
        assertTrue(workflow.contains("GITHUB_STEP_SUMMARY"));
        assertTrue(workflow.contains("actions/upload-artifact@"));
        assertTrue(workflow.contains("actions/download-artifact@"));
        assertTrue(workflow.contains("environment: aws-terraform-apply"));
        assertTrue(workflow.contains("needs: plan"));
        assertTrue(workflow.contains("terraform apply -input=false tfplan"));
        assertFalse(workflow.contains("terraform apply -auto-approve"));
    }

    private String readWorkflow() throws IOException {
        return Files.readString(Path.of(".github/workflows/terraform-deploy.yml"));
    }
}
