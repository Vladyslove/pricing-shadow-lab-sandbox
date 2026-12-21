package com.lab.pricing.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PriceAuditSnapshotRepository
        extends
            JpaRepository<PriceAuditSnapshotEntity, UUID> {

    Optional<PriceAuditSnapshotEntity> findByCalculationId(UUID calculationId);

    long countByCalculationId(UUID calculationId);
}
