package com.lab.pricing.events;

import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PriceUpdateService {

    public enum ApplyResult {
        APPLIED, STALE_OR_DUPLICATE
    }

    private final PriceUpdateRepository repository;

    public PriceUpdateService(PriceUpdateRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
    }

    @Transactional
    public ApplyResult apply(PriceUpdateEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        return repository.upsert(event) == 1 ? ApplyResult.APPLIED : ApplyResult.STALE_OR_DUPLICATE;
    }
}
