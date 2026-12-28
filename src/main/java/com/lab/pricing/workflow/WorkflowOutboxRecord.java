package com.lab.pricing.workflow;

import java.util.Objects;
import java.util.UUID;

public record WorkflowOutboxRecord(UUID eventId, UUID executionId, String payload,
        int attemptCount) {

    public WorkflowOutboxRecord {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(executionId, "executionId must not be null");
        Objects.requireNonNull(payload, "payload must not be null");
        if (attemptCount < 1) {
            throw new IllegalArgumentException("attemptCount must be positive.");
        }
    }
}
