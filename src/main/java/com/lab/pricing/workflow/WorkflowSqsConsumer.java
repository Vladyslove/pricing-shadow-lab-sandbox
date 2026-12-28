package com.lab.pricing.workflow;

import java.time.Duration;
import java.time.Instant;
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
import software.amazon.awssdk.services.sqs.model.ChangeMessageVisibilityRequest;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(prefix = "pricing.workflow.sqs", name = "enabled", havingValue = "true")
public class WorkflowSqsConsumer {

    private static final Logger LOGGER = LoggerFactory.getLogger(WorkflowSqsConsumer.class);
    private static final int WAIT_TIME_SECONDS = 1;

    private final SqsClient sqsClient;
    private final WorkflowSqsConfiguration.WorkflowSqsSettings settings;
    private final ObjectMapper objectMapper;
    private final WorkflowMessageHandlerRegistry handlerRegistry;
    private final WorkflowCompletionService completionService;
    private final WorkflowTelemetry telemetry;

    public WorkflowSqsConsumer(SqsClient sqsClient,
            WorkflowSqsConfiguration.WorkflowSqsSettings settings, ObjectMapper objectMapper,
            WorkflowMessageHandlerRegistry handlerRegistry,
            WorkflowCompletionService completionService, WorkflowTelemetry telemetry) {
        this.sqsClient = Objects.requireNonNull(sqsClient, "sqsClient must not be null");
        this.settings = Objects.requireNonNull(settings, "settings must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.handlerRegistry =
                Objects.requireNonNull(handlerRegistry, "handlerRegistry must not be null");
        this.completionService =
                Objects.requireNonNull(completionService, "completionService must not be null");
        this.telemetry = Objects.requireNonNull(telemetry, "telemetry must not be null");
    }

    @Scheduled(fixedDelayString = "${pricing.workflow.sqs.poll-interval-ms:1000}")
    public void receiveMessages() {
        List<Message> messages =
                sqsClient.receiveMessage(
                        ReceiveMessageRequest.builder().queueUrl(settings.queueUrl())
                                .maxNumberOfMessages(settings.maxMessages())
                                .waitTimeSeconds(WAIT_TIME_SECONDS)
                                .visibilityTimeout(settings.visibilityTimeoutSeconds())
                                .messageSystemAttributeNames(
                                        MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT)
                                .build())
                        .messages();
        for (Message message : messages) {
            process(message);
        }
    }

    private void process(Message message) {
        Observation observation = telemetry.startDeliveryObservation();
        WorkflowTelemetry.DeliveryOutcome outcome = WorkflowTelemetry.DeliveryOutcome.FAILED;
        try {
            WorkflowTransportEvent event;
            try {
                event = objectMapper.readValue(message.body(), WorkflowTransportEvent.class);
            } catch (RuntimeException exception) {
                LOGGER.error("Workflow SQS message envelope is invalid.", exception);
                return;
            }
            WorkflowDeliveryDecision decision =
                    completionService.begin(event, deliveryCount(message), Instant.now());
            switch (decision.action()) {
                case ALREADY_PROCESSED -> {
                    delete(message);
                    outcome = WorkflowTelemetry.DeliveryOutcome.DUPLICATE;
                }
                case SUCCEEDED -> {
                    delete(message);
                    outcome = WorkflowTelemetry.DeliveryOutcome.SUCCEEDED;
                }
                case DEAD_LETTERED -> {
                    outcome = WorkflowTelemetry.DeliveryOutcome.DEAD_LETTERED;
                }
                case BUSY -> {
                    defer(message, decision.nextAttemptAt());
                    outcome = WorkflowTelemetry.DeliveryOutcome.BUSY;
                }
                case DEFERRED -> {
                    defer(message, decision.nextAttemptAt());
                    outcome = WorkflowTelemetry.DeliveryOutcome.DEFERRED;
                }
                case STARTED -> {
                    telemetry.recordDelivery(WorkflowTelemetry.DeliveryOutcome.STARTED);
                    if (decision.attemptCount() == 1) {
                        telemetry.recordQueueAge(
                                Objects.requireNonNull(
                                        decision.queueAge(),
                                        "started delivery must include queue age"));
                    }
                    outcome = handle(message, event, decision.attemptCount());
                }
            }
        } catch (SdkException exception) {
            observation.error(exception);
            throw exception;
        } catch (RuntimeException exception) {
            observation.error(exception);
            LOGGER.error("Workflow SQS message processing failed.", exception);
        } finally {
            telemetry.recordDelivery(outcome);
            observation.lowCardinalityKeyValue("outcome", outcome.metricValue());
            observation.stop();
        }
    }

    private WorkflowTelemetry.DeliveryOutcome handle(
            Message message,
            WorkflowTransportEvent event,
            int attemptCount) {
        Instant processingStartedAt = Instant.now();
        boolean completed;
        try {
            WorkflowMessageHandler handler = handlerRegistry.handlerFor(event.workflowType());
            WorkflowHandlerResult result = handler.prepare(event);
            completed = completionService.complete(event, attemptCount, result);
            if (!completed && !completionService.isProcessed(event.eventId())) {
                telemetry.recordProcessing(
                        Duration.between(processingStartedAt, Instant.now()),
                        WorkflowTelemetry.ProcessingOutcome.FAILED);
                return WorkflowTelemetry.DeliveryOutcome.FAILED;
            }
        } catch (RuntimeException exception) {
            WorkflowDeliveryDecision decision =
                    completionService
                            .fail(event, attemptCount, failureCode(exception), Instant.now());
            telemetry.recordProcessing(
                    Duration.between(processingStartedAt, Instant.now()),
                    WorkflowTelemetry.ProcessingOutcome.FAILED);
            if (decision.action() == WorkflowDeliveryDecision.Action.DEFERRED) {
                defer(message, decision.nextAttemptAt());
            }
            LOGGER.error(
                    "Workflow SQS event {} failed on delivery attempt {}.",
                    event.eventId(),
                    attemptCount,
                    exception);
            if (decision.action() == WorkflowDeliveryDecision.Action.DEAD_LETTERED) {
                return WorkflowTelemetry.DeliveryOutcome.DEAD_LETTERED;
            }
            return WorkflowTelemetry.DeliveryOutcome.FAILED;
        }
        telemetry.recordProcessing(
                Duration.between(processingStartedAt, Instant.now()),
                WorkflowTelemetry.ProcessingOutcome.SUCCEEDED);
        delete(message);
        return completed
                ? WorkflowTelemetry.DeliveryOutcome.SUCCEEDED
                : WorkflowTelemetry.DeliveryOutcome.DUPLICATE;
    }

    private int deliveryCount(Message message) {
        String value = message.attributesAsStrings().get("ApproximateReceiveCount");
        if (value == null) {
            value = message.attributes().get(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT);
        }
        if (value == null) {
            throw new IllegalStateException("SQS omitted ApproximateReceiveCount.");
        }
        try {
            int count = Integer.parseInt(value);
            if (count < 1) {
                throw new NumberFormatException("Receive count must be positive.");
            }
            return count;
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("SQS returned an invalid ApproximateReceiveCount.",
                    exception);
        }
    }

    private void defer(Message message, Instant nextAttemptAt) {
        long delaySeconds = 1;
        if (nextAttemptAt != null) {
            long delayMillis = Duration.between(Instant.now(), nextAttemptAt).toMillis();
            delaySeconds = Math.max(1, (delayMillis + 999) / 1000);
        }
        int visibilitySeconds = (int) Math.min(delaySeconds, 43200);
        sqsClient.changeMessageVisibility(
                ChangeMessageVisibilityRequest.builder().queueUrl(settings.queueUrl())
                        .receiptHandle(message.receiptHandle()).visibilityTimeout(visibilitySeconds)
                        .build());
    }

    private String failureCode(RuntimeException exception) {
        if (exception instanceof IllegalArgumentException) {
            return "WORKFLOW_HANDLER_REJECTED";
        }
        return "WORKFLOW_HANDLER_FAILED";
    }

    private void delete(Message message) {
        sqsClient.deleteMessage(
                DeleteMessageRequest.builder().queueUrl(settings.queueUrl())
                        .receiptHandle(message.receiptHandle()).build());
    }
}
