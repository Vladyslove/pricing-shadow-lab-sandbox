package com.lab.pricing.workflow;

import java.time.Instant;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import io.micrometer.observation.Observation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

@Component
@ConditionalOnProperty(prefix = "pricing.workflow.sqs", name = "enabled", havingValue = "true")
public class WorkflowSqsOutboxPublisher {

    private static final Logger LOGGER = LoggerFactory.getLogger(WorkflowSqsOutboxPublisher.class);
    private static final int MAX_BATCH_SIZE = 1;

    private final SqsClient sqsClient;
    private final WorkflowOutboxRepository outboxRepository;
    private final WorkflowSqsConfiguration.WorkflowSqsSettings settings;
    private final WorkflowTelemetry telemetry;

    public WorkflowSqsOutboxPublisher(SqsClient sqsClient,
            WorkflowOutboxRepository outboxRepository,
            WorkflowSqsConfiguration.WorkflowSqsSettings settings, WorkflowTelemetry telemetry) {
        this.sqsClient = Objects.requireNonNull(sqsClient, "sqsClient must not be null");
        this.outboxRepository =
                Objects.requireNonNull(outboxRepository, "outboxRepository must not be null");
        this.settings = Objects.requireNonNull(settings, "settings must not be null");
        this.telemetry = Objects.requireNonNull(telemetry, "telemetry must not be null");
    }

    @Scheduled(fixedDelayString = "${pricing.workflow.sqs.poll-interval-ms:1000}")
    public void publishDueEvents() {
        Instant claimedAt = Instant.now();
        List<WorkflowOutboxRecord> records =
                outboxRepository.claimDue(
                        claimedAt,
                        claimedAt.plusSeconds(settings.leaseDurationSeconds()),
                        settings.publisherMaxAttempts(),
                        MAX_BATCH_SIZE);
        for (WorkflowOutboxRecord record : records) {
            publish(record);
        }
    }

    private void publish(WorkflowOutboxRecord record) {
        Instant publishStartedAt = Instant.now();
        Observation observation = telemetry.startOutboxPublishObservation();
        WorkflowTelemetry.PublishOutcome outcome = WorkflowTelemetry.PublishOutcome.FAILED;
        try {
            sqsClient.sendMessage(
                    SendMessageRequest.builder().queueUrl(settings.queueUrl())
                            .messageBody(record.payload()).build());
            int updated =
                    outboxRepository
                            .markPublished(record.eventId(), record.attemptCount(), Instant.now());
            if (updated != 1) {
                LOGGER.warn(
                        "Workflow outbox event {} was sent but its claim was no longer current.",
                        record.eventId());
            }
            outcome = WorkflowTelemetry.PublishOutcome.PUBLISHED;
        } catch (SdkException exception) {
            observation.error(exception);
            markFailed(record, exception);
        } finally {
            telemetry.recordOutboxPublish(
                    Duration.between(publishStartedAt, Instant.now()),
                    outcome);
            observation.lowCardinalityKeyValue("outcome", outcome.metricValue());
            observation.stop();
        }
    }

    private void markFailed(WorkflowOutboxRecord record, SdkException failure) {
        Instant now = Instant.now();
        boolean deadLettered = record.attemptCount() >= settings.publisherMaxAttempts();
        long retryDelay = deadLettered ? 0 : retryDelayMillis(record.attemptCount());
        String failureCode = failure.getClass().getSimpleName();
        int updated =
                outboxRepository.markFailed(
                        record.eventId(),
                        record.attemptCount(),
                        failureCode,
                        now.plusMillis(retryDelay),
                        deadLettered);
        if (updated != 1) {
            LOGGER.warn(
                    "Could not update workflow outbox event {} after send failure.",
                    record.eventId());
        }
        LOGGER.error(
                "Could not send workflow outbox event {} on attempt {}.",
                record.eventId(),
                record.attemptCount(),
                failure);
    }

    private long retryDelayMillis(int attemptCount) {
        int exponent = Math.min(attemptCount - 1, 30);
        long multiplier = 1L << exponent;
        if (settings.retryBaseDelayMillis() > settings.retryMaxDelayMillis() / multiplier) {
            return settings.retryMaxDelayMillis();
        }
        return settings.retryBaseDelayMillis() * multiplier;
    }
}
