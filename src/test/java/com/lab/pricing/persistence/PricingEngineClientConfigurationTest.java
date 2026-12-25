package com.lab.pricing.persistence;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

class PricingEngineClientConfigurationTest {

    @Test
    void createsRestClientWithoutBootBuilderAutoConfiguration() {
        PricingEngineClientConfiguration configuration = new PricingEngineClientConfiguration();

        assertNotNull(configuration.pricingEngineRestClient("http://pricing-engine:8081"));
    }
}
