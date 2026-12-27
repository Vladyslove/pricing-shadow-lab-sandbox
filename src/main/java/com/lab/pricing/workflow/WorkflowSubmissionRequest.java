package com.lab.pricing.workflow;

import tools.jackson.databind.JsonNode;

public record WorkflowSubmissionRequest(String tenantId, String idempotencyKey, String workflowType,
        int schemaVersion, JsonNode payload) {
}
