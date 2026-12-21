package com.lab.pricing.persistence;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.lab.pricing.core.pricing.NewPricingService;
import java.lang.reflect.Method;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

class HikariTransactionBoundaryTest {

    @Test
    void transactionBoundariesStopBeforeRestOrGraphqlSerialization() throws Exception {
        Method persist =
                PricingPersistenceService.class
                        .getMethod("persist", NewPricingService.PricingResult.class);
        Method query = PriceCalculationQueryService.class.getMethod("find", UUID.class);
        Method rest = PriceCalculationRestController.class.getMethod("find", UUID.class);
        Method graphql =
                PriceCalculationDataFetcher.class.getMethod("priceCalculation", String.class);

        assertNotNull(persist.getAnnotation(Transactional.class));
        assertNotNull(query.getAnnotation(Transactional.class));
        assertFalse(rest.isAnnotationPresent(Transactional.class));
        assertFalse(graphql.isAnnotationPresent(Transactional.class));
    }
}
