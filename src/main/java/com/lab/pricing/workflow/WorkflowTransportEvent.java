package com.lab.pricing.workflow;

import java.util.Objects;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record WorkflowTransportEvent(UUID eventId, UUID executionId, String tenantId,
        String workflowType, int schemaVersion, String payloadFingerprint, JsonNode payload) {

    public WorkflowTransportEvent {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(executionId, "executionId must not be null");
        requireText(tenantId, "tenantId");
        requireText(workflowType, "workflowType");
        requireText(payloadFingerprint, "payloadFingerprint");
        Objects.requireNonNull(payload, "payload must not be null");
        if (schemaVersion < 1 || !payload.isObject()) {
            throw new IllegalArgumentException("Workflow transport event is invalid.");
        }
    }

    private static void requireText(String value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank.");
        }
    }
}
