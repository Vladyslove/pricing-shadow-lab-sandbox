package com.lab.platform.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class WorkflowExecutionTest {

    private static final Instant ACCEPTED_AT = Instant.parse("2026-12-23T12:00:00Z");
    private static final ExponentialBackoff BACKOFF =
            new ExponentialBackoff(Duration.ofSeconds(2), Duration.ofSeconds(8));

    @Test
    void acceptsTenantScopedIdempotentExecutionWithoutStartingAnAttempt() {
        WorkflowExecution execution =
                WorkflowExecution.accept("tenant-1", "request-42", 3, ACCEPTED_AT);

        assertEquals("tenant-1", execution.tenantId());
        assertEquals("request-42", execution.idempotencyKey());
        assertEquals(WorkflowStatus.ACCEPTED, execution.status());
        assertEquals(0, execution.attemptCount());
        assertEquals(3, execution.maxAttempts());
        assertEquals(ACCEPTED_AT, execution.createdAt());
        assertEquals(ACCEPTED_AT, execution.updatedAt());
        assertNull(execution.nextAttemptAt());
    }

    @Test
    void startsAndCompletesAnExecutionExactlyOnce() {
        WorkflowExecution accepted =
                WorkflowExecution.accept("tenant-1", "request-42", 3, ACCEPTED_AT);

        WorkflowExecution running = accepted.startAttempt(ACCEPTED_AT.plusSeconds(1));
        WorkflowExecution completed = running.succeed(ACCEPTED_AT.plusSeconds(2));

        assertEquals(WorkflowStatus.RUNNING, running.status());
        assertEquals(1, running.attemptCount());
        assertEquals(WorkflowStatus.SUCCEEDED, completed.status());
        assertThrows(
                IllegalStateException.class,
                () -> completed.startAttempt(ACCEPTED_AT.plusSeconds(3)));
        assertThrows(
                IllegalStateException.class,
                () -> completed.succeed(ACCEPTED_AT.plusSeconds(3)));
    }

    @Test
    void schedulesFullJitterRetryAndRejectsAnEarlyAttempt() {
        WorkflowExecution running =
                WorkflowExecution.accept("tenant-1", "request-42", 3, ACCEPTED_AT)
                        .startAttempt(ACCEPTED_AT.plusSeconds(1));
        Instant failedAt = ACCEPTED_AT.plusSeconds(3);

        WorkflowExecution waiting = running.fail(failedAt, "UPSTREAM_TIMEOUT", BACKOFF, 0.5);

        assertEquals(WorkflowStatus.RETRY_WAIT, waiting.status());
        assertEquals(1, waiting.attemptCount());
        assertEquals(failedAt.plusSeconds(1), waiting.nextAttemptAt());
        assertEquals("UPSTREAM_TIMEOUT", waiting.lastFailureCode());
        assertThrows(
                IllegalStateException.class,
                () -> waiting.startAttempt(waiting.nextAttemptAt().minusMillis(1)));

        WorkflowExecution retry = waiting.startAttempt(waiting.nextAttemptAt());

        assertEquals(WorkflowStatus.RUNNING, retry.status());
        assertEquals(2, retry.attemptCount());
        assertNull(retry.nextAttemptAt());
    }

    @Test
    void capsExponentialBackoffAndDeadLettersAfterTheMaximumAttempt() {
        assertEquals(Duration.ofSeconds(2), BACKOFF.delayFor(1, 1));
        assertEquals(Duration.ofSeconds(4), BACKOFF.delayFor(2, 1));
        assertEquals(Duration.ofSeconds(8), BACKOFF.delayFor(3, 1));
        assertEquals(Duration.ofSeconds(8), BACKOFF.delayFor(10, 1));

        WorkflowExecution running =
                WorkflowExecution.accept("tenant-1", "request-42", 1, ACCEPTED_AT)
                        .startAttempt(ACCEPTED_AT.plusSeconds(1));
        WorkflowExecution deadLettered =
                running.fail(ACCEPTED_AT.plusSeconds(2), "VALIDATION_REJECTED", BACKOFF, 0.5);

        assertEquals(WorkflowStatus.DEAD_LETTERED, deadLettered.status());
        assertEquals(1, deadLettered.attemptCount());
        assertNull(deadLettered.nextAttemptAt());
        assertThrows(
                IllegalStateException.class,
                () -> deadLettered.startAttempt(ACCEPTED_AT.plusSeconds(3)));
    }

    @Test
    void rejectsInvalidInputAndInvalidRetrySamples() {
        assertThrows(
                IllegalArgumentException.class,
                () -> WorkflowExecution.accept(" ", "request-42", 3, ACCEPTED_AT));
        assertThrows(
                IllegalArgumentException.class,
                () -> WorkflowExecution.accept("tenant-1", " ", 3, ACCEPTED_AT));
        assertThrows(
                IllegalArgumentException.class,
                () -> WorkflowExecution.accept("tenant-1", "request-42", 0, ACCEPTED_AT));
        assertThrows(IllegalArgumentException.class, () -> BACKOFF.delayFor(0, 0.5));
        assertThrows(IllegalArgumentException.class, () -> BACKOFF.delayFor(1, 1.1));
        assertThrows(IllegalArgumentException.class, () -> BACKOFF.delayFor(1, -0.1));
        assertThrows(IllegalArgumentException.class, () -> BACKOFF.delayFor(1, Double.NaN));
    }

    @Test
    void rejectsNonMonotonicTimestampsAndFreeFormFailureText() {
        WorkflowExecution running =
                WorkflowExecution.accept("tenant-1", "request-42", 2, ACCEPTED_AT)
                        .startAttempt(ACCEPTED_AT.plusSeconds(1));

        assertThrows(IllegalArgumentException.class, () -> running.succeed(ACCEPTED_AT));
        assertThrows(
                IllegalArgumentException.class,
                () -> running.fail(
                        ACCEPTED_AT.plusSeconds(2),
                        "timeout for customer 123",
                        BACKOFF,
                        0.5));
    }

    @Test
    void rejectsUnsupportedBackoffDurations() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ExponentialBackoff(Duration.ZERO, Duration.ofSeconds(1)));
        assertThrows(
                IllegalArgumentException.class,
                () -> new ExponentialBackoff(Duration.ofSeconds(2), Duration.ofSeconds(1)));
        assertThrows(
                IllegalArgumentException.class,
                () -> new ExponentialBackoff(Duration.ofNanos(1), Duration.ofSeconds(1)));
        assertThrows(
                IllegalArgumentException.class,
                () -> new ExponentialBackoff(Duration.ofSeconds(Long.MAX_VALUE),
                        Duration.ofSeconds(Long.MAX_VALUE)));
    }

    @Test
    void jitteredExponentialBackoffCapsWhenTheNextDoubleWouldExceedMaximum() {
        ExponentialBackoff backoff =
                new ExponentialBackoff(Duration.ofSeconds(3), Duration.ofSeconds(5));

        assertEquals(Duration.ofSeconds(5), backoff.delayFor(2, 1));
    }

    @Test
    void rejectsInvalidAttemptBoundsAndExecutionIdentities() {
        assertThrows(
                IllegalArgumentException.class,
                () -> WorkflowExecution.accept("tenant-1", "request-42", 101, ACCEPTED_AT));
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkflowExecution("tenant-1", "request-42", WorkflowStatus.RUNNING, -1, 3,
                        ACCEPTED_AT, ACCEPTED_AT, null, null));
        assertThrows(
                IllegalArgumentException.class,
                () -> WorkflowExecution.accept("tenant-1", "x".repeat(129), 3, ACCEPTED_AT));
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkflowExecution("tenant-1", "request-42", WorkflowStatus.ACCEPTED, 1, 3,
                        ACCEPTED_AT, ACCEPTED_AT, null, null));
    }

    @Test
    void rejectsInconsistentStateInvariantsForEveryStatus() {
        assertInvalidExecution(WorkflowStatus.ACCEPTED, 0, 3, ACCEPTED_AT.plusSeconds(1), null);
        assertInvalidExecution(WorkflowStatus.ACCEPTED, 0, 3, null, "UPSTREAM_TIMEOUT");
        assertInvalidExecution(WorkflowStatus.RUNNING, 0, 3, null, null);
        assertInvalidExecution(WorkflowStatus.RUNNING, 1, 3, ACCEPTED_AT.plusSeconds(1), null);
        assertInvalidExecution(WorkflowStatus.RETRY_WAIT, 0, 3, ACCEPTED_AT, "UPSTREAM_TIMEOUT");
        assertInvalidExecution(WorkflowStatus.RETRY_WAIT, 3, 3, ACCEPTED_AT, "UPSTREAM_TIMEOUT");
        assertInvalidExecution(WorkflowStatus.RETRY_WAIT, 1, 3, null, "UPSTREAM_TIMEOUT");
        assertInvalidExecution(
                WorkflowStatus.RETRY_WAIT,
                1,
                3,
                ACCEPTED_AT.minusSeconds(1),
                "UPSTREAM_TIMEOUT");
        assertInvalidExecution(WorkflowStatus.SUCCEEDED, 0, 3, null, null);
        assertInvalidExecution(WorkflowStatus.SUCCEEDED, 1, 3, ACCEPTED_AT.plusSeconds(1), null);
        assertInvalidExecution(WorkflowStatus.DEAD_LETTERED, 1, 3, null, "UPSTREAM_TIMEOUT");
        assertInvalidExecution(
                WorkflowStatus.DEAD_LETTERED,
                3,
                3,
                ACCEPTED_AT.plusSeconds(1),
                "UPSTREAM_TIMEOUT");
    }

    @Test
    void scopesTheSameIdempotencyKeyToDifferentTenants() {
        WorkflowExecution firstTenant =
                WorkflowExecution.accept("tenant-1", "request-42", 2, ACCEPTED_AT);
        WorkflowExecution secondTenant =
                WorkflowExecution.accept("tenant-2", "request-42", 2, ACCEPTED_AT);

        assertEquals("tenant-1", firstTenant.tenantId());
        assertEquals("tenant-2", secondTenant.tenantId());
        assertEquals(firstTenant.idempotencyKey(), secondTenant.idempotencyKey());
        assertNotEquals(firstTenant, secondTenant);
    }

    private void assertInvalidExecution(
            WorkflowStatus status,
            int attemptCount,
            int maxAttempts,
            Instant nextAttemptAt,
            String failureCode) {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkflowExecution("tenant-1", "request-42", status, attemptCount,
                        maxAttempts, ACCEPTED_AT, ACCEPTED_AT, nextAttemptAt, failureCode));
    }
}
