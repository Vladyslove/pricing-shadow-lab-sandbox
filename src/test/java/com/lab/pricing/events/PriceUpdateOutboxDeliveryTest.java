package com.lab.pricing.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        classes = com.lab.pricing.persistence.PricingPersistenceApplication.class,
        properties = {
                "pricing.kafka.enabled=false",
                "pricing.outbox.enabled=true",
                "pricing.outbox.topic=price-update-applied",
                "pricing.outbox.poll-interval-ms=25",
                "pricing.outbox.max-attempts=2",
                "pricing.outbox.retry-base-delay-ms=1",
                "pricing.outbox.send-timeout-seconds=1"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PriceUpdateOutboxDeliveryTest {

    private static final String OUTBOX_TOPIC = "price-update-applied";

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing")
                    .withUsername("pricing").withPassword("pricing");

    @Autowired
    private PriceUpdateService updateService;
    @Autowired
    private PriceUpdateAvroCodec codec;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private ApplicationContext applicationContext;

    @MockitoBean
    private KafkaTemplate<String, byte[]> kafkaTemplate;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void deadLettersAfterBoundedRetriesAndCanReplayTheOriginalEvent() {
        PriceUpdateEvent event =
                event(
                        "outbox-replay-" + UUID.randomUUID(),
                        "outbox-replay-sku-" + UUID.randomUUID());
        AtomicInteger sendCount = new AtomicInteger();
        when(kafkaTemplate.send(eq(OUTBOX_TOPIC), anyString(), any(byte[].class)))
                .thenAnswer(invocation -> {
                    if (sendCount.getAndIncrement() < 2) {
                        return failedSend();
                    }
                    return CompletableFuture.completedFuture(null);
                });

        assertEquals(PriceUpdateService.ApplyResult.APPLIED, updateService.apply(event));
        awaitStatus(event.eventId(), "DEAD_LETTERED");
        assertEquals(2, attemptsFor(event.eventId()));

        Object replayService = applicationContext.getBean("priceUpdateOutboxReplayService");
        Boolean replayed =
                ReflectionTestUtils.invokeMethod(replayService, "replay", event.eventId());
        assertTrue(Boolean.TRUE.equals(replayed));

        awaitStatus(event.eventId(), "PUBLISHED");
        assertEquals(1, attemptsFor(event.eventId()));

        ArgumentCaptor<byte[]> payloads = ArgumentCaptor.forClass(byte[].class);
        verify(kafkaTemplate, times(3))
                .send(eq(OUTBOX_TOPIC), eq(event.eventId()), payloads.capture());
        List<byte[]> capturedPayloads = payloads.getAllValues();
        assertEquals(event, codec.decode(capturedPayloads.get(0)));
        assertEquals(event, codec.decode(capturedPayloads.get(2)));
        assertTrue(Arrays.equals(capturedPayloads.get(0), capturedPayloads.get(2)));
    }

    private CompletableFuture<SendResult<String, byte[]>> failedSend() {
        CompletableFuture<SendResult<String, byte[]>> result = new CompletableFuture<>();
        result.completeExceptionally(new KafkaException("Local broker is unavailable."));
        return result;
    }

    private int attemptsFor(String eventId) {
        return jdbcTemplate.queryForObject(
                "SELECT attempt_count FROM price_update_outbox WHERE event_id = ?",
                Integer.class,
                eventId);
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

    private PriceUpdateEvent event(String eventId, String sku) {
        return new PriceUpdateEvent(eventId, sku, new BigDecimal("18.25"), "EUR", 1,
                Instant.parse("2026-12-20T14:00:00Z"));
    }
}
