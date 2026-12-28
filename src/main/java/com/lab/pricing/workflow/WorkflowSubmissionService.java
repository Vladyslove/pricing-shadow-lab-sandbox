package com.lab.pricing.workflow;

import com.lab.platform.workflow.WorkflowExecution;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@Service
public class WorkflowSubmissionService {

    private static final int MAX_ATTEMPTS = 5;
    private static final int MAX_TENANT_ID_LENGTH = 128;
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;
    private static final int MAX_WORKFLOW_TYPE_LENGTH = 64;
    private static final String OUTBOX_EVENT_TYPE = "WORKFLOW_ACCEPTED";

    private final WorkflowExecutionRepository executionRepository;
    private final WorkflowOutboxRepository outboxRepository;
    private final WorkflowPayloadFingerprint fingerprint;
    private final ObjectMapper objectMapper;

    public WorkflowSubmissionService(WorkflowExecutionRepository executionRepository,
            WorkflowOutboxRepository outboxRepository, WorkflowPayloadFingerprint fingerprint,
            ObjectMapper objectMapper) {
        this.executionRepository =
                Objects.requireNonNull(executionRepository, "executionRepository must not be null");
        this.outboxRepository =
                Objects.requireNonNull(outboxRepository, "outboxRepository must not be null");
        this.fingerprint = Objects.requireNonNull(fingerprint, "fingerprint must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
    }

    @Transactional
    public WorkflowExecutionResponse submit(WorkflowSubmissionRequest request) {
        validate(request);
        Instant acceptedAt = Instant.now();
        WorkflowExecution execution =
                WorkflowExecution.accept(
                        request.tenantId(),
                        request.idempotencyKey(),
                        MAX_ATTEMPTS,
                        acceptedAt);
        WorkflowPayloadFingerprint.CanonicalPayload canonicalPayload =
                fingerprint.canonicalize(
                        request.workflowType(),
                        request.schemaVersion(),
                        request.payload());
        UUID executionId = UUID.randomUUID();

        if (!executionRepository.insertIfAbsent(
                executionId,
                request.workflowType(),
                request.schemaVersion(),
                canonicalPayload,
                execution)) {
            PersistedWorkflowExecution existing =
                    executionRepository.findByTenantAndIdempotencyKey(
                            request.tenantId(),
                            request.idempotencyKey()).orElseThrow(
                                    () -> new IllegalStateException(
                                            "Workflow conflict row was not found."));
            if (!existing.payloadFingerprint().equals(canonicalPayload.fingerprint())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Idempotency key was already used for a different workflow payload.");
            }
            return response(existing, true);
        }

        UUID eventId = UUID.randomUUID();
        outboxRepository.enqueue(
                eventId,
                executionId,
                OUTBOX_EVENT_TYPE,
                outboxPayload(eventId, executionId, request, canonicalPayload),
                acceptedAt);
        return response(
                executionId,
                request.workflowType(),
                request.schemaVersion(),
                execution,
                null,
                false);
    }

    @Transactional(readOnly = true)
    public Optional<WorkflowExecutionResponse> find(String tenantId, UUID executionId) {
        requireText(tenantId, "tenantId", MAX_TENANT_ID_LENGTH);
        Objects.requireNonNull(executionId, "executionId must not be null");
        return executionRepository.findByTenantAndExecutionId(tenantId, executionId)
                .map(record -> response(record, false));
    }

    private void validate(WorkflowSubmissionRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        requireText(request.tenantId(), "tenantId", MAX_TENANT_ID_LENGTH);
        requireText(request.idempotencyKey(), "idempotencyKey", MAX_IDEMPOTENCY_KEY_LENGTH);
        if (request.workflowType() == null
                || request.workflowType().length() > MAX_WORKFLOW_TYPE_LENGTH
                || !request.workflowType().matches("[A-Z][A-Z0-9_]{0,63}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "workflowType must be an uppercase identifier of at most 64 characters.");
        }
        if (request.schemaVersion() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "schemaVersion must be a positive integer.");
        }
        if (request.payload() == null || !request.payload().isObject()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "payload must be a JSON object.");
        }
    }

    private static void requireText(String value, String name, int maximumLength) {
        if (value == null || value.isBlank() || value.length() > maximumLength) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    name + " must contain between one and " + maximumLength + " characters.");
        }
    }

    private String outboxPayload(
            UUID eventId,
            UUID executionId,
            WorkflowSubmissionRequest request,
            WorkflowPayloadFingerprint.CanonicalPayload canonicalPayload) {
        try {
            ObjectNode event = objectMapper.createObjectNode();
            event.put("eventId", eventId.toString());
            event.put("executionId", executionId.toString());
            event.put("tenantId", request.tenantId());
            event.put("workflowType", request.workflowType());
            event.put("schemaVersion", request.schemaVersion());
            event.put("payloadFingerprint", canonicalPayload.fingerprint());
            event.set("payload", objectMapper.readTree(canonicalPayload.payloadJson()));
            return objectMapper.writeValueAsString(event);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Workflow outbox payload could not be serialized.",
                    exception);
        }
    }

    private WorkflowExecutionResponse response(
            PersistedWorkflowExecution stored,
            boolean replayed) {
        return response(
                stored.executionId(),
                stored.workflowType(),
                stored.schemaVersion(),
                stored.execution(),
                stored.resultReference(),
                replayed);
    }

    private static WorkflowExecutionResponse response(
            UUID executionId,
            String workflowType,
            int schemaVersion,
            WorkflowExecution execution,
            UUID resultReference,
            boolean replayed) {
        return new WorkflowExecutionResponse(executionId, execution.tenantId(), workflowType,
                schemaVersion, execution.status(), execution.attemptCount(),
                execution.maxAttempts(), execution.createdAt(), execution.updatedAt(),
                execution.nextAttemptAt(), execution.lastFailureCode(), resultReference, replayed);
    }
}
