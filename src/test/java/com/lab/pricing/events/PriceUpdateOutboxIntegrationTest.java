package com.lab.pricing.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        classes = com.lab.pricing.persistence.PricingPersistenceApplication.class,
        properties = {
                "pricing.kafka.enabled=true",
                "pricing.outbox.enabled=true",
                "pricing.outbox.topic=price-update-applied",
                "pricing.outbox.poll-interval-ms=25",
                "pricing.outbox.max-attempts=3",
                "pricing.outbox.retry-base-delay-ms=1"})
@Import(PriceUpdateOutboxIntegrationTest.ProbeConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PriceUpdateOutboxIntegrationTest {

    private static final String GROUP_ID = "price-update-outbox-test-" + UUID.randomUUID();

    @Container
    private static final KafkaContainer KAFKA =
            new KafkaContainer(DockerImageName.parse("apache/kafka:3.8.0"));

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing")
                    .withUsername("pricing").withPassword("pricing");

    @Autowired
    private PriceUpdateRepository repository;
    @Autowired
    private PriceUpdateService updateService;
    @Autowired
    private PriceUpdateAvroCodec codec;
    @Autowired
    private KafkaTemplate<String, byte[]> kafkaTemplate;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private KafkaListenerEndpointRegistry listenerRegistry;
    @Autowired
    private OutboxProbe outboxProbe;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("spring.kafka.consumer.group-id", () -> GROUP_ID);
    }

    @BeforeEach
    void waitForKafkaListeners() {
        ContainerTestUtils
                .waitForAssignment(listenerRegistry.getListenerContainer("priceUpdateListener"), 1);
        ContainerTestUtils.waitForAssignment(
                listenerRegistry.getListenerContainer("priceUpdateOutboxProbe"),
                1);
        outboxProbe.clear();
    }

    @Test
    void publishesOnlyAppliedPriceUpdatesUsingTheExistingAvroContract() throws Exception {
        String sku = "outbox-" + UUID.randomUUID();
        PriceUpdateEvent event = event("outbox-event-" + UUID.randomUUID(), sku, "12.34", 2);

        kafkaTemplate.send("price-updates", sku, codec.encode(event)).get();
        kafkaTemplate.send("price-updates", sku, codec.encode(event)).get();

        ConsumerRecord<String, byte[]> message = outboxProbe.poll(Duration.ofSeconds(10));
        assertNotNull(message);
        assertEquals(event.eventId(), message.key());
        assertEquals(event, codec.decode(message.value()));
        assertEquals(1, outboxCountForSku(sku));
        awaitStatus(event.eventId(), "PUBLISHED");
        assertEquals(2, repository.findCurrent(sku).orElseThrow().version());
    }

    @Test
    void rollsBackThePriceUpdateIfTheOutboxRejectsAReusedEventId() {
        String eventId = "outbox-conflict-" + UUID.randomUUID();
        String firstSku = "outbox-first-" + UUID.randomUUID();
        String secondSku = "outbox-second-" + UUID.randomUUID();

        assertEquals(
                PriceUpdateService.ApplyResult.APPLIED,
                updateService.apply(event(eventId, firstSku, "10.00", 1)));

        assertThrows(
                RuntimeException.class,
                () -> updateService.apply(event(eventId, secondSku, "11.00", 1)));

        assertFalse(repository.findCurrent(secondSku).isPresent());
        assertEquals(1, outboxCountForSku(firstSku));
        assertEquals(0, outboxCountForSku(secondSku));
    }

    private int outboxCountForSku(String sku) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM price_update_outbox WHERE sku = ?",
                Integer.class,
                sku);
    }

    private void awaitStatus(String eventId, String expectedStatus) {
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            String status =
                    jdbcTemplate.queryForObject(
                            "SELECT status FROM price_update_outbox WHERE event_id = ?",
                            String.class,
                            eventId);
            assertEquals(expectedStatus, status);
        });
    }

    private PriceUpdateEvent event(String eventId, String sku, String amount, long version) {
        return new PriceUpdateEvent(eventId, sku, new BigDecimal(amount), "EUR", version,
                Instant.parse("2026-12-20T14:00:00Z"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ProbeConfiguration {

        @Bean
        OutboxProbe outboxProbe() {
            return new OutboxProbe();
        }
    }

    static class OutboxProbe {

        private final BlockingQueue<ConsumerRecord<String, byte[]>> messages =
                new LinkedBlockingQueue<>();

        @KafkaListener(
                id = "priceUpdateOutboxProbe",
                topics = "${pricing.outbox.topic}",
                groupId = "price-update-outbox-probe")
        void receive(ConsumerRecord<String, byte[]> message) {
            messages.add(message);
        }

        ConsumerRecord<String, byte[]> poll(Duration timeout) throws InterruptedException {
            return messages.poll(timeout.toMillis(), TimeUnit.MILLISECONDS);
        }

        void clear() {
            messages.clear();
        }
    }
}
