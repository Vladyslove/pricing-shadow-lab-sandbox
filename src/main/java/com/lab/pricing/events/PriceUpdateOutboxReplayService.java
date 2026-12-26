package com.lab.pricing.events;

import java.time.Instant;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service("priceUpdateOutboxReplayService")
@ConditionalOnProperty(prefix = "pricing.outbox", name = "enabled", havingValue = "true")
public class PriceUpdateOutboxReplayService {

    private final PriceUpdateOutboxRepository repository;

    public PriceUpdateOutboxReplayService(PriceUpdateOutboxRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
    }

    public boolean replay(String eventId) {
        Objects.requireNonNull(eventId, "eventId must not be null");
        if (eventId.isBlank()) {
            throw new IllegalArgumentException("eventId must not be blank.");
        }
        return repository.replayDeadLetter(eventId, Instant.now()) == 1;
    }
}
