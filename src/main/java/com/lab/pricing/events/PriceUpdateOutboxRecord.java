package com.lab.pricing.events;

import java.util.Objects;

public record PriceUpdateOutboxRecord(String eventId, byte[] payload, int attemptCount) {

    public PriceUpdateOutboxRecord {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(payload, "payload must not be null");
        if (attemptCount < 1) {
            throw new IllegalArgumentException("attemptCount must be positive.");
        }
        payload = payload.clone();
    }

    @Override
    public byte[] payload() {
        return payload.clone();
    }
}
