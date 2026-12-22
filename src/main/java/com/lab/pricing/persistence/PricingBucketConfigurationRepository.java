package com.lab.pricing.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PricingBucketConfigurationRepository
        extends
            JpaRepository<PricingBucketConfigurationEntity, String> {
}
