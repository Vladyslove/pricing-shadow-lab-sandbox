package com.lab.pricing.persistence;

import com.lab.pricing.workflow.routing.PricingMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "pricing_bucket_configuration")
public class PricingBucketConfigurationEntity {

    @Id
    @Column(name = "bucket", nullable = false, length = 32)
    private String bucket;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 20)
    private PricingMode mode;

    @Column(name = "canary_percentage", nullable = false)
    private int canaryPercentage;

    protected PricingBucketConfigurationEntity() {
    }

    public PricingMode getMode() {
        return mode;
    }

    public int getCanaryPercentage() {
        return canaryPercentage;
    }
}
