package com.lab.pricing.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@EmbeddedKafka(
        partitions = 1,
        topics = "price-updates",
        bootstrapServersProperty = "spring.kafka.bootstrap-servers")
@SpringBootTest(
        classes = com.lab.pricing.persistence.PricingPersistenceApplication.class,
        properties = "pricing.kafka.enabled=true")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PriceUpdateIntegrationTest {

    private static final String GROUP_ID = "price-update-test-" + UUID.randomUUID();

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing")
                    .withUsername("pricing").withPassword("pricing");

    @Autowired
    private PriceUpdateRepository repository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PriceUpdateService updateService;
    @Autowired
    private PriceUpdateAvroCodec codec;
    @Autowired
    private KafkaTemplate<String, byte[]> kafkaTemplate;
    @Autowired
    private KafkaListenerEndpointRegistry listenerRegistry;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.consumer.group-id", () -> GROUP_ID);
    }

    @BeforeEach
    void waitForKafkaListenerAssignment() {
        ContainerTestUtils
                .waitForAssignment(listenerRegistry.getListenerContainer("priceUpdateListener"), 1);
    }

    @Test
    void onlyAppliesStrictlyNewerVersionsAcrossDuplicatesAndOutOfOrderEvents() {
        String sku = "upsert-" + UUID.randomUUID();

        assertEquals(
                PriceUpdateService.ApplyResult.APPLIED,
                updateService.apply(event("event-v4", sku, "12.00", 4)));
        assertEquals(
                PriceUpdateService.ApplyResult.STALE_OR_DUPLICATE,
                updateService.apply(event("event-v3", sku, "10.00", 3)));
        assertEquals(
                PriceUpdateService.ApplyResult.STALE_OR_DUPLICATE,
                updateService.apply(event("event-v4-retry", sku, "12.00", 4)));
        assertEquals(
                PriceUpdateService.ApplyResult.APPLIED,
                updateService.apply(event("event-v5", sku, "14.00", 5)));

        PriceUpdateRepository.ProductPrice current = repository.findCurrent(sku).orElseThrow();
        assertEquals(5, current.version());
        assertEquals("event-v5", current.eventId());
        assertEquals(0, new BigDecimal("14.00").compareTo(current.amount()));
        assertEquals("EUR", current.currencyCode());
    }

    @Test
    void kafkaListenerDecodesAvroAndCommitsOnlyNewerPriceVersions() throws Exception {
        String sku = "kafka-" + UUID.randomUUID();
        kafkaTemplate.send("price-updates", sku, codec.encode(event("kafka-v2", sku, "22.00", 2)))
                .get();
        kafkaTemplate.send("price-updates", sku, codec.encode(event("kafka-v1", sku, "11.00", 1)))
                .get();
        kafkaTemplate
                .send("price-updates", sku, codec.encode(event("kafka-v2-retry", sku, "22.00", 2)))
                .get();
        kafkaTemplate.send("price-updates", sku, codec.encode(event("kafka-v3", sku, "24.00", 3)))
                .get();

        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            PriceUpdateRepository.ProductPrice current = repository.findCurrent(sku).orElse(null);
            assertNotNull(current);
            assertEquals(3, current.version());
            assertEquals("kafka-v3", current.eventId());
            assertEquals(0, new BigDecimal("24.00").compareTo(current.amount()));
        });
    }

    @Test
    void doesNotWriteOutboxRowsWhenTheFeatureFlagIsDisabled() {
        String eventId = "outbox-disabled-" + UUID.randomUUID();
        String sku = "outbox-disabled-" + UUID.randomUUID();

        assertEquals(
                PriceUpdateService.ApplyResult.APPLIED,
                updateService.apply(event(eventId, sku, "9.50", 1)));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM price_update_outbox WHERE event_id = ?",
                        Integer.class,
                        eventId));
    }

    private PriceUpdateEvent event(String eventId, String sku, String amount, long version) {
        return new PriceUpdateEvent(eventId, sku, new BigDecimal(amount), "EUR", version,
                Instant.parse("2026-12-20T14:00:00Z"));
    }
}
