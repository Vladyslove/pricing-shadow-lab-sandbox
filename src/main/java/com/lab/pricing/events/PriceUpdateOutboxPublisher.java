package com.lab.pricing.events;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "pricing.outbox", name = "enabled", havingValue = "true")
public class PriceUpdateOutboxPublisher {

    private static final Logger LOGGER = LoggerFactory.getLogger(PriceUpdateOutboxPublisher.class);
    private static final int MAX_EVENTS_PER_POLL = 20;
    private static final int MAX_ERROR_LENGTH = 1024;

    private final PriceUpdateOutboxRepository repository;
    private final KafkaTemplate<String, byte[]> kafkaTemplate;
    private final String topic;
    private final int maxAttempts;
    private final long retryBaseDelayMillis;
    private final long retryMaxDelayMillis;
    private final long leaseDurationSeconds;
    private final long sendTimeoutSeconds;

    public PriceUpdateOutboxPublisher(PriceUpdateOutboxRepository repository,
            KafkaTemplate<String, byte[]> kafkaTemplate,
            @Value("${pricing.outbox.topic}") String topic,
            @Value("${pricing.outbox.max-attempts:5}") int maxAttempts,
            @Value("${pricing.outbox.poll-interval-ms:1000}") long pollIntervalMillis,
            @Value("${pricing.outbox.retry-base-delay-ms:1000}") long retryBaseDelayMillis,
            @Value("${pricing.outbox.retry-max-delay-ms:60000}") long retryMaxDelayMillis,
            @Value("${pricing.outbox.lease-duration-seconds:30}") long leaseDurationSeconds,
            @Value("${pricing.outbox.send-timeout-seconds:10}") long sendTimeoutSeconds) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
        this.kafkaTemplate =
                Objects.requireNonNull(kafkaTemplate, "kafkaTemplate must not be null");
        this.topic = Objects.requireNonNull(topic, "topic must not be null");
        if (topic.isBlank()) {
            throw new IllegalArgumentException("topic must not be blank.");
        }
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be positive.");
        }
        if (pollIntervalMillis < 1) {
            throw new IllegalArgumentException("pollIntervalMillis must be positive.");
        }
        if (retryBaseDelayMillis < 1 || retryMaxDelayMillis < retryBaseDelayMillis) {
            throw new IllegalArgumentException("Retry delays must be positive and ordered.");
        }
        if (sendTimeoutSeconds < 1 || leaseDurationSeconds <= sendTimeoutSeconds) {
            throw new IllegalArgumentException(
                    "leaseDurationSeconds must exceed a positive send timeout.");
        }
        this.maxAttempts = maxAttempts;
        this.retryBaseDelayMillis = retryBaseDelayMillis;
        this.retryMaxDelayMillis = retryMaxDelayMillis;
        this.leaseDurationSeconds = leaseDurationSeconds;
        this.sendTimeoutSeconds = sendTimeoutSeconds;
    }

    @Scheduled(fixedDelayString = "${pricing.outbox.poll-interval-ms:1000}")
    public void publishDueEvents() {
        for (int eventCount = 0; eventCount < MAX_EVENTS_PER_POLL; eventCount++) {
            Instant claimedAt = Instant.now();
            List<PriceUpdateOutboxRecord> records =
                    repository.claimDue(
                            claimedAt,
                            claimedAt.plusSeconds(leaseDurationSeconds),
                            maxAttempts,
                            1);
            if (records.isEmpty()) {
                return;
            }
            if (!publish(records.get(0))) {
                return;
            }
        }
    }

    private boolean publish(PriceUpdateOutboxRecord record) {
        try {
            kafkaTemplate.send(topic, record.eventId(), record.payload())
                    .get(sendTimeoutSeconds, TimeUnit.SECONDS);
            markPublished(record);
            return true;
        } catch (InterruptedException exception) {
            try {
                markFailed(record, exception);
            } finally {
                Thread.currentThread().interrupt();
            }
            return false;
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            markFailed(record, exception);
            return true;
        }
    }

    private void markPublished(PriceUpdateOutboxRecord record) {
        int updated =
                repository.markPublished(record.eventId(), record.attemptCount(), Instant.now());
        if (updated != 1) {
            LOGGER.warn(
                    "Outbox event {} was published but its claim was no longer current.",
                    record.eventId());
        }
    }

    private void markFailed(PriceUpdateOutboxRecord record, Exception failure) {
        Instant now = Instant.now();
        boolean deadLettered = record.attemptCount() >= maxAttempts;
        long delayMillis = deadLettered ? 0 : retryDelayMillis(record.attemptCount());
        int updated =
                repository.markFailed(
                        record.eventId(),
                        record.attemptCount(),
                        errorMessage(failure),
                        now,
                        now.plusMillis(delayMillis),
                        deadLettered);
        if (updated != 1) {
            LOGGER.warn(
                    "Could not update the outbox state for event {} after delivery failure.",
                    record.eventId());
        }
        LOGGER.error(
                "Failed to publish outbox event {} on attempt {}.",
                record.eventId(),
                record.attemptCount(),
                failure);
        if (deadLettered) {
            LOGGER.error("Outbox event {} moved to the dead-letter state.", record.eventId());
        }
    }

    private long retryDelayMillis(int attemptCount) {
        int exponent = Math.min(attemptCount - 1, 30);
        long multiplier = 1L << exponent;
        if (retryBaseDelayMillis > retryMaxDelayMillis / multiplier) {
            return retryMaxDelayMillis;
        }
        return retryBaseDelayMillis * multiplier;
    }

    private String errorMessage(Exception failure) {
        String message = failure.getMessage();
        if (message == null || message.isBlank()) {
            message = failure.getClass().getSimpleName();
        }
        return message.length() <= MAX_ERROR_LENGTH
                ? message
                : message.substring(0, MAX_ERROR_LENGTH);
    }
}
