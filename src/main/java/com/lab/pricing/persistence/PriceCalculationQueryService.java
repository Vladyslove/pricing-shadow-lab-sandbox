package com.lab.pricing.persistence;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PriceCalculationQueryService {

    private final PriceCalculationRepository repository;
    private final PriceCalculationMapper calculationMapper;

    public PriceCalculationQueryService(PriceCalculationRepository repository,
            PriceCalculationMapper calculationMapper) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
        this.calculationMapper =
                Objects.requireNonNull(calculationMapper, "calculationMapper must not be null");
    }

    @Transactional(readOnly = true)
    public Optional<PriceCalculationView> find(UUID id) {
        Objects.requireNonNull(id, "id must not be null");
        return repository.findById(id).map(calculationMapper::toView);
    }
}
