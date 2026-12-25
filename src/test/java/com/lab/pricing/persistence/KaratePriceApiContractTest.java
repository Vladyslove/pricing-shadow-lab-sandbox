package com.lab.pricing.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.intuit.karate.Results;
import com.intuit.karate.Runner;
import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.pricing.NewPricingService;
import com.lab.pricing.api.PricingCalculationResult;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        classes = PricingPersistenceApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class KaratePriceApiContractTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing")
                    .withUsername("pricing").withPassword("pricing");

    @LocalServerPort
    private int port;
    @Autowired
    private PricingPersistenceService persistenceService;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void checksRestAndGraphqlContractFeatures() {
        String calculationId = persistExamplePrice();
        System.setProperty("pricing.api.baseUrl", "http://localhost:" + port);
        System.setProperty("pricing.api.calculationId", calculationId);
        try {
            Results results = Runner.path("classpath:com/lab/pricing/api").parallel(1);
            assertEquals(0, results.getFailCount(), results.getErrorMessages());
        } finally {
            System.clearProperty("pricing.api.baseUrl");
            System.clearProperty("pricing.api.calculationId");
        }
    }

    private String persistExamplePrice() {
        Currency eur = Currency.getInstance("EUR");
        OrderContext order =
                new OrderContext("karate-order", Bucket.TOURS,
                        List.of(
                                new OrderItem("karate-tour",
                                        new Money(new BigDecimal("19.00"), eur), 1, true)),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, null, eur);
        NewPricingService.PricingResult result = new NewPricingService().price(order);
        PricingCalculationResult apiResult =
                new PricingCalculationResult(result.breakdown(), result.auditRecord());
        return persistenceService.persist(apiResult).calculationId().toString();
    }
}
