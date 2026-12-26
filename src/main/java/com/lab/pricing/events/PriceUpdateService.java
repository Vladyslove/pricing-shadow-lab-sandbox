package com.lab.pricing.events;

import java.time.Instant;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PriceUpdateService {

    public enum ApplyResult {
        APPLIED, STALE_OR_DUPLICATE
    }

    private final PriceUpdateRepository repository;
    private final PriceUpdateOutboxRepository outboxRepository;
    private final PriceUpdateAvroCodec codec;
    private final boolean outboxEnabled;

    public PriceUpdateService(PriceUpdateRepository repository,
            PriceUpdateOutboxRepository outboxRepository, PriceUpdateAvroCodec codec,
            @Value("${pricing.outbox.enabled:false}") boolean outboxEnabled) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
        this.outboxRepository =
                Objects.requireNonNull(outboxRepository, "outboxRepository must not be null");
        this.codec = Objects.requireNonNull(codec, "codec must not be null");
        this.outboxEnabled = outboxEnabled;
    }

    @Transactional
    public ApplyResult apply(PriceUpdateEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        if (repository.upsert(event) != 1) {
            return ApplyResult.STALE_OR_DUPLICATE;
        }
        if (outboxEnabled) {
            outboxRepository.enqueue(event, codec.encode(event), Instant.now());
        }
        return ApplyResult.APPLIED;
    }
}
