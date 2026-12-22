package com.lab.pricing.persistence;

import com.lab.pricing.core.migration.PricingMigrationRouter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PricingRoutingConfiguration {

    @Bean
    public PricingMigrationRouter pricingMigrationRouter() {
        return new PricingMigrationRouter();
    }
}
