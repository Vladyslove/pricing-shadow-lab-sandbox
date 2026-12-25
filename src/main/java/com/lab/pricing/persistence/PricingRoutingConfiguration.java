package com.lab.pricing.persistence;

import com.lab.pricing.workflow.routing.PricingMigrationRouter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@Configuration
@EnableConfigurationProperties(PricingRoutingProperties.class)
public class PricingRoutingConfiguration {

    @Bean
    public PricingMigrationRouter pricingMigrationRouter() {
        return new PricingMigrationRouter();
    }
}
