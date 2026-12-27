package com.lab.pricing.workflow;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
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

    public WorkflowSqsConsumer(SqsClient sqsClient,
            WorkflowSqsConfiguration.WorkflowSqsSettings settings, ObjectMapper objectMapper,
            WorkflowMessageHandlerRegistry handlerRegistry,
            WorkflowCompletionService completionService) {
        this.sqsClient = Objects.requireNonNull(sqsClient, "sqsClient must not be null");
        this.settings = Objects.requireNonNull(settings, "settings must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.handlerRegistry =
                Objects.requireNonNull(handlerRegistry, "handlerRegistry must not be null");
        this.completionService =
                Objects.requireNonNull(completionService, "completionService must not be null");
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
        WorkflowTransportEvent event;
        try {
            event = objectMapper.readValue(message.body(), WorkflowTransportEvent.class);
        } catch (RuntimeException exception) {
            LOGGER.error("Workflow SQS message envelope is invalid.", exception);
            return;
        }
        try {
            WorkflowDeliveryDecision decision =
                    completionService.begin(event, deliveryCount(message), Instant.now());
            switch (decision.action()) {
                case ALREADY_PROCESSED, SUCCEEDED -> delete(message);
                case DEAD_LETTERED -> {
                    // Leave the message unacknowledged for the queue redrive policy.
                }
                case BUSY, DEFERRED -> defer(message, decision.nextAttemptAt());
                case STARTED -> handle(message, event, decision.attemptCount());
            }
        } catch (SdkException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            LOGGER.error("Workflow SQS message processing failed.", exception);
        }
    }

    private void handle(Message message, WorkflowTransportEvent event, int attemptCount) {
        try {
            WorkflowMessageHandler handler = handlerRegistry.handlerFor(event.workflowType());
            WorkflowHandlerResult result = handler.prepare(event);
            if (completionService.complete(event, attemptCount, result)
                    || completionService.isProcessed(event.eventId())) {
                delete(message);
            }
        } catch (RuntimeException exception) {
            WorkflowDeliveryDecision decision =
                    completionService
                            .fail(event, attemptCount, failureCode(exception), Instant.now());
            if (decision.action() == WorkflowDeliveryDecision.Action.DEFERRED) {
                defer(message, decision.nextAttemptAt());
            }
            LOGGER.error(
                    "Workflow SQS event {} failed on delivery attempt {}.",
                    event.eventId(),
                    attemptCount,
                    exception);
        }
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
