package com.lab.pricing.workflow;

import com.lab.platform.workflow.ExponentialBackoff;
import com.lab.platform.workflow.WorkflowExecution;
import com.lab.platform.workflow.WorkflowStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(prefix = "pricing.workflow.sqs", name = "enabled", havingValue = "true")
public class WorkflowCompletionService {

    private static final String DELIVERY_EXHAUSTED = "DELIVERY_EXHAUSTED";
    private static final String PROCESSOR_LEASE_EXPIRED = "PROCESSOR_LEASE_EXPIRED";

    private final WorkflowExecutionRepository executionRepository;
    private final WorkflowOutboxRepository outboxRepository;
    private final WorkflowInboxRepository inboxRepository;
    private final WorkflowPayloadFingerprint fingerprint;
    private final WorkflowSqsConfiguration.WorkflowSqsSettings settings;
    private final ExponentialBackoff backoff;

    public WorkflowCompletionService(WorkflowExecutionRepository executionRepository,
            WorkflowOutboxRepository outboxRepository, WorkflowInboxRepository inboxRepository,
            WorkflowPayloadFingerprint fingerprint,
            WorkflowSqsConfiguration.WorkflowSqsSettings settings) {
        this.executionRepository =
                Objects.requireNonNull(executionRepository, "executionRepository must not be null");
        this.outboxRepository =
                Objects.requireNonNull(outboxRepository, "outboxRepository must not be null");
        this.inboxRepository =
                Objects.requireNonNull(inboxRepository, "inboxRepository must not be null");
        this.fingerprint = Objects.requireNonNull(fingerprint, "fingerprint must not be null");
        this.settings = Objects.requireNonNull(settings, "settings must not be null");
        this.backoff =
                new ExponentialBackoff(Duration.ofMillis(settings.retryBaseDelayMillis()),
                        Duration.ofMillis(settings.retryMaxDelayMillis()));
    }

    @Transactional(readOnly = true)
    public boolean isProcessed(UUID eventId) {
        return inboxRepository.isProcessed(Objects.requireNonNull(eventId, "eventId"));
    }

    @Transactional
    public WorkflowDeliveryDecision begin(
            WorkflowTransportEvent event,
            int deliveryCount,
            Instant now) {
        Objects.requireNonNull(event, "event must not be null");
        Objects.requireNonNull(now, "now must not be null");
        if (deliveryCount < 1) {
            throw new IllegalArgumentException("deliveryCount must be positive.");
        }
        PersistedWorkflowExecution stored = lockExecution(event);
        WorkflowExecution execution = stored.execution();
        if (inboxRepository.isProcessed(event.eventId())) {
            return decision(WorkflowDeliveryDecision.Action.ALREADY_PROCESSED, execution);
        }
        if (execution.status() == WorkflowStatus.SUCCEEDED) {
            return decision(WorkflowDeliveryDecision.Action.SUCCEEDED, execution);
        }
        if (execution.status() == WorkflowStatus.DEAD_LETTERED) {
            return decision(WorkflowDeliveryDecision.Action.DEAD_LETTERED, execution);
        }
        if (deliveryCount >= execution.maxAttempts()
                && execution.status() != WorkflowStatus.RETRY_WAIT) {
            executionRepository
                    .deadLetter(event.tenantId(), event.executionId(), DELIVERY_EXHAUSTED, now);
            return new WorkflowDeliveryDecision(WorkflowDeliveryDecision.Action.DEAD_LETTERED,
                    execution.maxAttempts(), null);
        }
        if (execution.status() == WorkflowStatus.RUNNING) {
            Instant leaseUntil = stored.leaseUntil();
            if (leaseUntil != null && leaseUntil.isAfter(now)) {
                return new WorkflowDeliveryDecision(WorkflowDeliveryDecision.Action.BUSY,
                        execution.attemptCount(), leaseUntil);
            }
            WorkflowExecution retry =
                    execution.fail(
                            now,
                            PROCESSOR_LEASE_EXPIRED,
                            backoff,
                            ThreadLocalRandom.current().nextDouble());
            persistTransition(event, execution, retry, null);
            if (retry.status() == WorkflowStatus.DEAD_LETTERED) {
                return decision(WorkflowDeliveryDecision.Action.DEAD_LETTERED, retry);
            }
            return decision(WorkflowDeliveryDecision.Action.DEFERRED, retry);
        }
        if (execution.status() == WorkflowStatus.RETRY_WAIT
                && execution.nextAttemptAt().isAfter(now)) {
            return decision(WorkflowDeliveryDecision.Action.DEFERRED, execution);
        }

        WorkflowExecution running = execution.startAttempt(now);
        Instant leaseUntil = now.plusSeconds(settings.visibilityTimeoutSeconds());
        persistTransition(event, execution, running, leaseUntil);
        Duration queueAge = Duration.between(execution.createdAt(), now);
        return new WorkflowDeliveryDecision(WorkflowDeliveryDecision.Action.STARTED,
                running.attemptCount(), running.nextAttemptAt(),
                queueAge.isNegative() ? Duration.ZERO : queueAge);
    }

    @Transactional
    public boolean complete(
            WorkflowTransportEvent event,
            int attemptCount,
            WorkflowHandlerResult result) {
        Objects.requireNonNull(result, "result must not be null");
        PersistedWorkflowExecution stored = lockExecution(event);
        WorkflowExecution running = stored.execution();
        if (inboxRepository.isProcessed(event.eventId())) {
            return false;
        }
        if (running.status() != WorkflowStatus.RUNNING || running.attemptCount() != attemptCount) {
            throw new IllegalStateException("Workflow delivery attempt is no longer current.");
        }

        UUID resultReference =
                Objects.requireNonNull(result.persist(), "result reference must not be null");
        Instant completedAt = notBefore(Instant.now(), running.updatedAt());
        if (!inboxRepository
                .record(event.eventId(), event.executionId(), resultReference, completedAt)) {
            throw new IllegalStateException("Workflow inbox event was already recorded.");
        }
        int updated =
                executionRepository.complete(
                        event.tenantId(),
                        event.executionId(),
                        attemptCount,
                        resultReference,
                        completedAt);
        if (updated != 1) {
            throw new IllegalStateException("Workflow execution could not be completed.");
        }
        return true;
    }

    @Transactional
    public WorkflowDeliveryDecision fail(
            WorkflowTransportEvent event,
            int attemptCount,
            String failureCode,
            Instant failedAt) {
        PersistedWorkflowExecution stored = lockExecution(event);
        WorkflowExecution running = stored.execution();
        if (inboxRepository.isProcessed(event.eventId())) {
            return decision(WorkflowDeliveryDecision.Action.ALREADY_PROCESSED, running);
        }
        if (running.status() != WorkflowStatus.RUNNING || running.attemptCount() != attemptCount) {
            return stateDecision(running, stored.leaseUntil());
        }
        WorkflowExecution failed =
                running.fail(
                        notBefore(failedAt, running.updatedAt()),
                        failureCode,
                        backoff,
                        ThreadLocalRandom.current().nextDouble());
        persistTransition(event, running, failed, null);
        return stateDecision(failed, null);
    }

    private WorkflowDeliveryDecision stateDecision(
            WorkflowExecution execution,
            Instant leaseUntil) {
        if (execution.status() == WorkflowStatus.SUCCEEDED) {
            return decision(WorkflowDeliveryDecision.Action.SUCCEEDED, execution);
        }
        if (execution.status() == WorkflowStatus.DEAD_LETTERED) {
            return decision(WorkflowDeliveryDecision.Action.DEAD_LETTERED, execution);
        }
        if (execution.status() == WorkflowStatus.RUNNING) {
            return new WorkflowDeliveryDecision(WorkflowDeliveryDecision.Action.BUSY,
                    execution.attemptCount(), leaseUntil);
        }
        return decision(WorkflowDeliveryDecision.Action.DEFERRED, execution);
    }

    private void persistTransition(
            WorkflowTransportEvent event,
            WorkflowExecution previous,
            WorkflowExecution next,
            Instant leaseUntil) {
        int updated =
                executionRepository.updateState(
                        event.tenantId(),
                        event.executionId(),
                        previous.status(),
                        previous.attemptCount(),
                        next,
                        leaseUntil);
        if (updated != 1) {
            throw new IllegalStateException("Workflow execution transition was not persisted.");
        }
    }

    private static WorkflowDeliveryDecision decision(
            WorkflowDeliveryDecision.Action action,
            WorkflowExecution execution) {
        return new WorkflowDeliveryDecision(action, execution.attemptCount(),
                execution.nextAttemptAt());
    }

    private static Instant notBefore(Instant timestamp, Instant floor) {
        Objects.requireNonNull(timestamp, "timestamp must not be null");
        Objects.requireNonNull(floor, "floor must not be null");
        return timestamp.isBefore(floor) ? floor : timestamp;
    }

    private PersistedWorkflowExecution lockExecution(WorkflowTransportEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        if (!outboxRepository.hasAcceptedEvent(event.eventId(), event.executionId())) {
            throw new IllegalArgumentException("Workflow event is not present in the outbox.");
        }
        PersistedWorkflowExecution execution =
                executionRepository
                        .lockByTenantAndExecutionId(event.tenantId(), event.executionId())
                        .orElseThrow(
                                () -> new IllegalArgumentException(
                                        "Workflow execution does not exist for this tenant."));
        WorkflowPayloadFingerprint.CanonicalPayload canonicalPayload =
                fingerprint
                        .canonicalize(event.workflowType(), event.schemaVersion(), event.payload());
        if (!execution.workflowType().equals(event.workflowType())
                || execution.schemaVersion() != event.schemaVersion()
                || !execution.payloadFingerprint().equals(event.payloadFingerprint())
                || !execution.payloadFingerprint().equals(canonicalPayload.fingerprint())) {
            throw new IllegalArgumentException("Workflow event does not match stored execution.");
        }
        return execution;
    }
}
