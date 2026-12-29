package com.lab.pricing.architecture;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class TerraformGithubActionsWorkflowTest {

    @Test
    void pullRequestsValidateTerraformWithoutApplying() throws IOException {
        String workflow = readWorkflow();
        int validateStart = workflow.indexOf("  validate:");
        int planStart = workflow.indexOf("  plan:", validateStart);

        assertTrue(workflow.contains("pull_request:"));
        assertTrue(workflow.contains("terraform fmt -check -recursive"));
        assertTrue(workflow.contains("-backend=false"));
        assertTrue(workflow.contains("terraform -chdir=\"$module\" validate"));
        assertTrue(workflow.contains("terraform -chdir=\"$module\" test"));
        assertTrue(validateStart >= 0);
        assertTrue(planStart > validateStart);
        assertFalse(workflow.substring(validateStart, planStart).contains("terraform apply"));
    }

    @Test
    void manualMainRunShowsPlanBeforeApprovedApply() throws IOException {
        String workflow = readWorkflow();

        assertTrue(workflow.contains("workflow_dispatch:"));
        assertTrue(workflow.contains("inputs.enable_eks"));
        assertTrue(workflow.contains("inputs.allow_eks_destroy"));
        assertTrue(workflow.contains("inputs.enable_workflow_sqs"));
        assertTrue(workflow.contains("inputs.allow_workflow_sqs_destroy"));
        assertTrue(workflow.contains("vars.AWS_EKS_ADMIN_CIDR"));
        assertTrue(workflow.contains("vars.AWS_EKS_ADMIN_ROLE_ARN"));
        assertTrue(workflow.contains("TF_VAR_enable_eks"));
        assertTrue(workflow.contains("TF_VAR_enable_workflow_sqs"));
        assertTrue(workflow.contains("plan deletes workflow SQS resources"));
        assertTrue(workflow.contains("plan deletes EKS resources"));
        assertTrue(workflow.contains("terraform plan"));
        assertTrue(workflow.contains("terraform show -no-color"));
        assertTrue(workflow.contains("GITHUB_STEP_SUMMARY"));
        assertTrue(workflow.contains("actions/upload-artifact@"));
        assertTrue(workflow.contains("actions/download-artifact@"));
        assertTrue(workflow.contains("id-token: write"));
        assertTrue(workflow.contains("environment: aws-terraform-plan"));
        assertTrue(workflow.contains("environment: aws-terraform-apply"));
        assertTrue(workflow.contains("role-to-assume:"));
        assertTrue(workflow.contains("vars.AWS_GITHUB_OIDC_PROVIDER_ARN"));
        assertTrue(workflow.contains("vars.AWS_GITHUB_REPOSITORY_OWNER_ID"));
        assertTrue(workflow.contains("vars.AWS_GITHUB_REPOSITORY_ID"));
        assertFalse(workflow.contains("vars.GITHUB_OIDC_PROVIDER_ARN"));
        assertTrue(workflow.contains("needs: plan"));
        assertTrue(workflow.contains("terraform apply -input=false tfplan"));
        assertFalse(workflow.contains("terraform apply -auto-approve"));
        assertFalse(workflow.contains("AWS_ACCESS_KEY_ID"));
        assertInstanceOf(Map.class, new Yaml().load(workflow));
    }

    @Test
    void bootstrapStateUsesASeparateRemoteS3KeyAfterMigration() throws IOException {
        String bootstrap = Files.readString(Path.of("terraform/bootstrap/versions.tf"));
        String cloudPlan = Files.readString(Path.of("docs/cloud-deployment-plan.md"));

        assertTrue(bootstrap.contains("backend \"s3\" {}"));
        assertTrue(cloudPlan.contains("bootstrap/terraform.tfstate"));
        assertTrue(cloudPlan.contains("terraform init -migrate-state"));
        assertTrue(cloudPlan.contains("use_lockfile=true"));
    }

    private String readWorkflow() throws IOException {
        return Files.readString(Path.of(".github/workflows/terraform-deploy.yml"));
    }
}
