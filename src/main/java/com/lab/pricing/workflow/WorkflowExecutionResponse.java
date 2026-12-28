package com.lab.pricing.workflow;

import com.lab.platform.workflow.WorkflowStatus;
import java.time.Instant;
import java.util.UUID;

public record WorkflowExecutionResponse(UUID executionId, String tenantId, String workflowType,
        int schemaVersion, WorkflowStatus status, int attemptCount, int maxAttempts,
        Instant createdAt, Instant updatedAt, Instant nextAttemptAt, String lastFailureCode,
        UUID resultReference, boolean replayed) {
}
