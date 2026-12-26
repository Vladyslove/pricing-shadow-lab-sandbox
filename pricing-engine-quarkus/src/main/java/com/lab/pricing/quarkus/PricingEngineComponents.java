package com.lab.pricing.quarkus;

import com.lab.pricing.core.pricing.LegacyInventoryPricer;
import com.lab.pricing.core.pricing.NewPricingService;
import com.lab.pricing.core.shadow.ShadowComparator;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

@ApplicationScoped
public class PricingEngineComponents {
    @Produces
    @ApplicationScoped
    LegacyInventoryPricer legacyInventoryPricer() {
        return new LegacyInventoryPricer();
    }

    @Produces
    @ApplicationScoped
    NewPricingService newPricingService() {
        return new NewPricingService();
    }

    @Produces
    @ApplicationScoped
    ShadowComparator shadowComparator() {
        return new ShadowComparator();
    }
}
