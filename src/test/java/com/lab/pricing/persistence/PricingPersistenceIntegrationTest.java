package com.lab.pricing.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = PricingPersistenceApplication.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PricingPersistenceIntegrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing")
                    .withUsername("pricing").withPassword("pricing");

    @Autowired
    private PricingPersistenceService persistenceService;
    @Autowired
    private PriceCalculationRepository calculationRepository;
    @Autowired
    private PriceAuditSnapshotRepository snapshotRepository;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void EnversTracksStateChangesWhileCustomSnapshotRemainsImmutable() {
        PricingCalculationResult result = priceOrder();
        PricingPersistenceService.PersistenceReceipt receipt = persistenceService.persist(result);

        PriceCalculationEntity persisted =
                calculationRepository.findById(receipt.calculationId()).orElseThrow();
        assertEquals(0, new BigDecimal("19.00").compareTo(persisted.getBaseAmount()));

        persistenceService.changeRuleVersion(receipt.calculationId(), "pricing-v2");
        List<String> revisions = persistenceService.getRuleVersionHistory(receipt.calculationId());
        PriceAuditSnapshotEntity snapshot =
                snapshotRepository.findByCalculationId(receipt.calculationId()).orElseThrow();

        assertEquals(2, revisions.size());
        assertEquals("pricing-v1", revisions.getFirst());
        assertEquals("pricing-v2", revisions.getLast());
        assertEquals(1, snapshotRepository.countByCalculationId(receipt.calculationId()));
        assertEquals("pricing-v1", snapshot.getRuleVersion());
        assertEquals(0, new BigDecimal("19.00").compareTo(snapshot.getFinalTotal()));
        assertNotNull(snapshot.getInputsSnapshot());
    }

    private PricingCalculationResult priceOrder() {
        Currency eur = Currency.getInstance("EUR");
        OrderContext order =
                new OrderContext("persisted-order", Bucket.TOURS, List.of(
                        new OrderItem("tour-a", new Money(new BigDecimal("19.00"), eur), 1, true)),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, null, eur);
        NewPricingService.PricingResult result = new NewPricingService().price(order);
        return new PricingCalculationResult(result.breakdown(), result.auditRecord());
    }
}
