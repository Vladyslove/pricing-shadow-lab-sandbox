package com.lab.pricing.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "pricing_runtime_settings")
public class PricingRuntimeSettingsEntity {

    @Id
    @Column(name = "id", nullable = false)
    private Short id;

    @Column(name = "kill_switch_enabled", nullable = false)
    private boolean killSwitchEnabled;

    protected PricingRuntimeSettingsEntity() {
    }

    public boolean isKillSwitchEnabled() {
        return killSwitchEnabled;
    }
}
