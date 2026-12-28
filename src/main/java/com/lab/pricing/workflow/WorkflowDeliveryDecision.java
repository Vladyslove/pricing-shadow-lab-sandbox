package com.lab.pricing.workflow;

import java.time.Instant;
import java.time.Duration;
import java.util.Objects;

public record WorkflowDeliveryDecision(Action action, int attemptCount, Instant nextAttemptAt,
        Duration queueAge) {

    public WorkflowDeliveryDecision(Action action, int attemptCount, Instant nextAttemptAt) {
        this(action, attemptCount, nextAttemptAt, null);
    }

    public enum Action {
        STARTED, ALREADY_PROCESSED, SUCCEEDED, DEAD_LETTERED, DEFERRED, BUSY
    }

    public WorkflowDeliveryDecision {
        Objects.requireNonNull(action, "action must not be null");
        if (attemptCount < 0) {
            throw new IllegalArgumentException("attemptCount must not be negative.");
        }
    }
}
