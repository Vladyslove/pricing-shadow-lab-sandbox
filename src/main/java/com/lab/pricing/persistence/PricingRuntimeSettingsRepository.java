package com.lab.pricing.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PricingRuntimeSettingsRepository
        extends
            JpaRepository<PricingRuntimeSettingsEntity, Short> {
}
