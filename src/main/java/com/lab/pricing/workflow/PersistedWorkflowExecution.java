package com.lab.pricing.workflow;

import com.lab.platform.workflow.WorkflowExecution;

record PersistedWorkflowExecution(java.util.UUID executionId, String workflowType,
        int schemaVersion, String payloadFingerprint, WorkflowExecution execution) {
}
