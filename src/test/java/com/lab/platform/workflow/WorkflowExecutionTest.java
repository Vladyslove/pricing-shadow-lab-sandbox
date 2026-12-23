package com.lab.platform.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class WorkflowExecutionTest {

    private static final Instant ACCEPTED_AT = Instant.parse("2026-12-23T12:00:00Z");

    @Test
    void acceptsTenantScopedIdempotentExecutionWithoutStartingAnAttempt() throws Exception {
        Object execution = accept("tenant-1", "request-42", 3, ACCEPTED_AT);

        assertEquals("tenant-1", value(execution, "tenantId"));
        assertEquals("request-42", value(execution, "idempotencyKey"));
        assertEquals("ACCEPTED", value(execution, "status").toString());
        assertEquals(0, value(execution, "attemptCount"));
        assertEquals(3, value(execution, "maxAttempts"));
        assertEquals(ACCEPTED_AT, value(execution, "createdAt"));
        assertEquals(ACCEPTED_AT, value(execution, "updatedAt"));
        assertNull(value(execution, "nextAttemptAt"));
    }

    @Test
    void startsAndCompletesAnExecutionExactlyOnce() throws Exception {
        Object accepted = accept("tenant-1", "request-42", 3, ACCEPTED_AT);

        Object running =
                invoke(
                        accepted,
                        "startAttempt",
                        new Class<?>[]{Instant.class},
                        ACCEPTED_AT.plusSeconds(1));
        Object completed =
                invoke(
                        running,
                        "succeed",
                        new Class<?>[]{Instant.class},
                        ACCEPTED_AT.plusSeconds(2));

        assertEquals("RUNNING", value(running, "status").toString());
        assertEquals(1, value(running, "attemptCount"));
        assertEquals("SUCCEEDED", value(completed, "status").toString());
        assertThrows(
                IllegalStateException.class,
                () -> invoke(
                        completed,
                        "startAttempt",
                        new Class<?>[]{Instant.class},
                        ACCEPTED_AT.plusSeconds(3)));
        assertThrows(
                IllegalStateException.class,
                () -> invoke(
                        completed,
                        "succeed",
                        new Class<?>[]{Instant.class},
                        ACCEPTED_AT.plusSeconds(3)));
    }

    @Test
    void schedulesFullJitterRetryAndRejectsAnEarlyAttempt() throws Exception {
        Object backoff = backoff();
        Instant failedAt = ACCEPTED_AT.plusSeconds(3);
        Object accepted = accept("tenant-1", "request-42", 3, ACCEPTED_AT);
        Object active =
                invoke(
                        accepted,
                        "startAttempt",
                        new Class<?>[]{Instant.class},
                        ACCEPTED_AT.plusSeconds(1));
        Object waiting =
                invoke(
                        active,
                        "fail",
                        new Class<?>[]{
                                Instant.class,
                                String.class,
                                backoff.getClass(),
                                double.class},
                        failedAt,
                        "UPSTREAM_TIMEOUT",
                        backoff,
                        0.5);

        assertEquals("RETRY_WAIT", value(waiting, "status").toString());
        assertEquals(1, value(waiting, "attemptCount"));
        assertEquals(failedAt.plusSeconds(1), value(waiting, "nextAttemptAt"));
        assertEquals("UPSTREAM_TIMEOUT", value(waiting, "lastFailureCode"));
        assertThrows(
                IllegalStateException.class,
                () -> invoke(
                        waiting,
                        "startAttempt",
                        new Class<?>[]{Instant.class},
                        ((Instant) value(waiting, "nextAttemptAt")).minusMillis(1)));

        Object retry =
                invoke(
                        waiting,
                        "startAttempt",
                        new Class<?>[]{Instant.class},
                        value(waiting, "nextAttemptAt"));

        assertEquals("RUNNING", value(retry, "status").toString());
        assertEquals(2, value(retry, "attemptCount"));
        assertNull(value(retry, "nextAttemptAt"));
    }

    @Test
    void capsExponentialBackoffAndDeadLettersAfterTheMaximumAttempt() throws Exception {
        Object backoff = backoff();
        assertEquals(Duration.ofSeconds(2), backoffDelay(backoff, 1, 1));
        assertEquals(Duration.ofSeconds(4), backoffDelay(backoff, 2, 1));
        assertEquals(Duration.ofSeconds(8), backoffDelay(backoff, 3, 1));
        assertEquals(Duration.ofSeconds(8), backoffDelay(backoff, 10, 1));

        Object running =
                invoke(
                        invoke(
                                accept("tenant-1", "request-42", 1, ACCEPTED_AT),
                                "startAttempt",
                                new Class<?>[]{Instant.class},
                                ACCEPTED_AT.plusSeconds(1)),
                        "fail",
                        new Class<?>[]{
                                Instant.class,
                                String.class,
                                backoff.getClass(),
                                double.class},
                        ACCEPTED_AT.plusSeconds(2),
                        "VALIDATION_REJECTED",
                        backoff,
                        0.5);

        assertEquals("DEAD_LETTERED", value(running, "status").toString());
        assertEquals(1, value(running, "attemptCount"));
        assertNull(value(running, "nextAttemptAt"));
        assertThrows(
                IllegalStateException.class,
                () -> invoke(
                        running,
                        "startAttempt",
                        new Class<?>[]{Instant.class},
                        ACCEPTED_AT.plusSeconds(3)));
    }

    @Test
    void rejectsInvalidInputAndInvalidRetrySamples() throws Exception {
        Object backoff = backoff();
        assertThrows(
                IllegalArgumentException.class,
                () -> accept(" ", "request-42", 3, ACCEPTED_AT));
        assertThrows(IllegalArgumentException.class, () -> accept("tenant-1", " ", 3, ACCEPTED_AT));
        assertThrows(
                IllegalArgumentException.class,
                () -> accept("tenant-1", "request-42", 0, ACCEPTED_AT));
        assertThrows(IllegalArgumentException.class, () -> backoffDelay(backoff, 0, 0.5));
        assertThrows(IllegalArgumentException.class, () -> backoffDelay(backoff, 1, 1.1));
    }

    private Object accept(String tenantId, String key, int maxAttempts, Instant at)
            throws Exception {
        return invoke(
                executionType(),
                "accept",
                new Class<?>[]{String.class, String.class, int.class, Instant.class},
                tenantId,
                key,
                maxAttempts,
                at);
    }

    private Object backoff() throws Exception {
        Class<?> type = Class.forName("com.lab.platform.workflow.ExponentialBackoff");
        return type.getConstructor(Duration.class, Duration.class)
                .newInstance(Duration.ofSeconds(2), Duration.ofSeconds(8));
    }

    private Duration backoffDelay(Object backoff, int attempt, double sample) {
        return (Duration) invoke(
                backoff,
                "delayFor",
                new Class<?>[]{int.class, double.class},
                attempt,
                sample);
    }

    private Class<?> executionType() throws ClassNotFoundException {
        return Class.forName("com.lab.platform.workflow.WorkflowExecution");
    }

    private Object value(Object target, String methodName) {
        return invoke(target, methodName, new Class<?>[0]);
    }

    private Object invoke(
            Object target,
            String methodName,
            Class<?>[] parameterTypes,
            Object... arguments) {
        try {
            boolean isStaticCall = target instanceof Class<?>;
            Class<?> type = isStaticCall ? (Class<?>) target : target.getClass();
            Method method = type.getMethod(methodName, parameterTypes);
            return method.invoke(isStaticCall ? null : target, arguments);
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new AssertionError(cause);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }
}
