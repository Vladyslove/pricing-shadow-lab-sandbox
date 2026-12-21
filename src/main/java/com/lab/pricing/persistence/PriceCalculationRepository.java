package com.lab.pricing.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PriceCalculationRepository extends JpaRepository<PriceCalculationEntity, UUID> {
}
