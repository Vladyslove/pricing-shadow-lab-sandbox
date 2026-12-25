package com.lab.platform.workflow;

import java.time.Duration;
import java.util.Objects;

public record ExponentialBackoff(Duration initialDelay, Duration maximumDelay) {

    public ExponentialBackoff {
        Objects.requireNonNull(initialDelay, "initialDelay must not be null");
        Objects.requireNonNull(maximumDelay, "maximumDelay must not be null");
        if (initialDelay.isNegative() || initialDelay.isZero()
                || maximumDelay.compareTo(initialDelay) < 0) {
            throw new IllegalArgumentException(
                    "Delays must be positive and maximumDelay must be at least initialDelay.");
        }
        try {
            if (initialDelay.toMillis() < 1 || maximumDelay.toMillis() < 1) {
                throw new IllegalArgumentException("Delays must be at least one millisecond.");
            }
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Delays must fit in milliseconds.", exception);
        }
    }

    public Duration delayFor(int failedAttempt, double jitterSample) {
        if (failedAttempt < 1) {
            throw new IllegalArgumentException("failedAttempt must be positive.");
        }
        if (!Double.isFinite(jitterSample) || jitterSample < 0 || jitterSample > 1) {
            throw new IllegalArgumentException("jitterSample must be between zero and one.");
        }

        long delayMillis = initialDelay.toMillis();
        long maximumMillis = maximumDelay.toMillis();
        for (int attempt = 1; attempt < failedAttempt && delayMillis < maximumMillis; attempt++) {
            delayMillis = delayMillis > maximumMillis / 2 ? maximumMillis : delayMillis * 2;
        }
        long jitteredMillis = (long) Math.floor((double) delayMillis * jitterSample);
        return Duration.ofMillis(jitteredMillis);
    }
}
