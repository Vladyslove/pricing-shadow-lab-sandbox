package com.lab.pricing.engine;

import com.lab.pricing.core.pricing.LegacyInventoryPricer;
import com.lab.pricing.core.pricing.NewPricingService;
import com.lab.pricing.core.shadow.ShadowComparator;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class PricingEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(PricingEngineApplication.class, args);
    }

    @Bean
    public LegacyInventoryPricer legacyInventoryPricer() {
        return new LegacyInventoryPricer();
    }

    @Bean
    public NewPricingService newPricingService() {
        return new NewPricingService();
    }

    @Bean
    public ShadowComparator shadowComparator() {
        return new ShadowComparator();
    }
}
