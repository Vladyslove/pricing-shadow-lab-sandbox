package com.lab.platform.workflow;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public record WorkflowExecution(String tenantId, String idempotencyKey, WorkflowStatus status,
        int attemptCount, int maxAttempts, Instant createdAt, Instant updatedAt,
        Instant nextAttemptAt, String lastFailureCode) {

    private static final int MAX_ATTEMPTS = 100;
    private static final int MAX_IDENTITY_LENGTH = 128;
    private static final int MAX_FAILURE_CODE_LENGTH = 64;

    public WorkflowExecution {
        requireText(tenantId, "tenantId", MAX_IDENTITY_LENGTH);
        requireText(idempotencyKey, "idempotencyKey", MAX_IDENTITY_LENGTH);
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("updatedAt must not precede createdAt.");
        }
        if (maxAttempts < 1 || maxAttempts > MAX_ATTEMPTS) {
            throw new IllegalArgumentException("maxAttempts must be between 1 and 100.");
        }
        if (attemptCount < 0 || attemptCount > maxAttempts) {
            throw new IllegalArgumentException("attemptCount is outside its valid range.");
        }
        if (lastFailureCode != null) {
            requireFailureCode(lastFailureCode);
        }
        validateState(status, attemptCount, maxAttempts, updatedAt, nextAttemptAt, lastFailureCode);
    }

    public static WorkflowExecution accept(
            String tenantId,
            String idempotencyKey,
            int maxAttempts,
            Instant acceptedAt) {
        return new WorkflowExecution(tenantId, idempotencyKey, WorkflowStatus.ACCEPTED, 0,
                maxAttempts, acceptedAt, acceptedAt, null, null);
    }

    public WorkflowExecution startAttempt(Instant startedAt) {
        requireNondecreasingTime(startedAt);
        if (status == WorkflowStatus.ACCEPTED) {
            return running(startedAt);
        }
        if (status == WorkflowStatus.RETRY_WAIT) {
            if (startedAt.isBefore(nextAttemptAt)) {
                throw new IllegalStateException("The retry delay has not elapsed.");
            }
            return running(startedAt);
        }
        throw new IllegalStateException("Only accepted or retry-wait executions can start.");
    }

    public WorkflowExecution succeed(Instant completedAt) {
        requireRunning();
        requireNondecreasingTime(completedAt);
        return new WorkflowExecution(tenantId, idempotencyKey, WorkflowStatus.SUCCEEDED,
                attemptCount, maxAttempts, createdAt, completedAt, null, lastFailureCode);
    }

    public WorkflowExecution fail(
            Instant failedAt,
            String failureCode,
            ExponentialBackoff backoff,
            double jitterSample) {
        requireRunning();
        requireNondecreasingTime(failedAt);
        requireFailureCode(failureCode);
        Objects.requireNonNull(backoff, "backoff must not be null");
        Duration retryDelay = backoff.delayFor(attemptCount, jitterSample);

        if (attemptCount == maxAttempts) {
            return new WorkflowExecution(tenantId, idempotencyKey, WorkflowStatus.DEAD_LETTERED,
                    attemptCount, maxAttempts, createdAt, failedAt, null, failureCode);
        }

        Instant nextAttempt = failedAt.plus(retryDelay);
        return new WorkflowExecution(tenantId, idempotencyKey, WorkflowStatus.RETRY_WAIT,
                attemptCount, maxAttempts, createdAt, failedAt, nextAttempt, failureCode);
    }

    private WorkflowExecution running(Instant startedAt) {
        return new WorkflowExecution(tenantId, idempotencyKey, WorkflowStatus.RUNNING,
                attemptCount + 1, maxAttempts, createdAt, startedAt, null, lastFailureCode);
    }

    private void requireRunning() {
        if (status != WorkflowStatus.RUNNING) {
            throw new IllegalStateException("Only running executions can complete.");
        }
    }

    private void requireNondecreasingTime(Instant timestamp) {
        Objects.requireNonNull(timestamp, "timestamp must not be null");
        if (timestamp.isBefore(updatedAt)) {
            throw new IllegalArgumentException("timestamp must not precede updatedAt.");
        }
    }

    private static void validateState(
            WorkflowStatus status,
            int attemptCount,
            int maxAttempts,
            Instant updatedAt,
            Instant nextAttemptAt,
            String lastFailureCode) {
        switch (status) {
            case ACCEPTED -> {
                if (attemptCount != 0 || nextAttemptAt != null || lastFailureCode != null) {
                    throw new IllegalArgumentException("Accepted executions cannot have attempts.");
                }
            }
            case RUNNING -> {
                if (attemptCount == 0 || nextAttemptAt != null) {
                    throw new IllegalArgumentException("Running executions require an attempt.");
                }
            }
            case RETRY_WAIT -> {
                if (attemptCount == 0 || attemptCount >= maxAttempts || nextAttemptAt == null) {
                    throw new IllegalArgumentException("Retry-wait state is inconsistent.");
                }
                requireFailureCode(lastFailureCode);
                if (nextAttemptAt.isBefore(updatedAt)) {
                    throw new IllegalArgumentException("nextAttemptAt must not precede updatedAt.");
                }
            }
            case SUCCEEDED -> {
                if (attemptCount == 0 || nextAttemptAt != null) {
                    throw new IllegalArgumentException("Succeeded executions require an attempt.");
                }
            }
            case DEAD_LETTERED -> {
                if (attemptCount != maxAttempts || nextAttemptAt != null) {
                    throw new IllegalArgumentException("Dead-letter state is inconsistent.");
                }
                requireFailureCode(lastFailureCode);
            }
        }
    }

    private static void requireText(String value, String name, int maximumLength) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isBlank() || value.length() > maximumLength) {
            throw new IllegalArgumentException(
                    name + " must contain between one and " + maximumLength + " characters.");
        }
    }

    private static void requireFailureCode(String value) {
        Objects.requireNonNull(value, "failureCode must not be null");
        if (!value.matches("[A-Z][A-Z0-9_]{0,63}")) {
            throw new IllegalArgumentException(
                    "failureCode must be a stable uppercase code of at most 64 characters.");
        }
    }
}
