package com.lab.pricing.workflow;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.SqsClientBuilder;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "pricing.workflow.sqs", name = "enabled", havingValue = "true")
@EnableScheduling
public class WorkflowSqsConfiguration {

    @Bean
    public SqsClient workflowSqsClient(
            @Value("${pricing.workflow.sqs.region:${AWS_REGION:eu-north-1}}") String region,
            @Value("${pricing.workflow.sqs.endpoint:}") String endpoint,
            @Value("${pricing.workflow.sqs.access-key:}") String accessKey,
            @Value("${pricing.workflow.sqs.secret-key:}") String secretKey) {
        SqsClientBuilder builder =
                SqsClient.builder().region(Region.of(region)).overrideConfiguration(
                        ClientOverrideConfiguration.builder().apiCallTimeout(Duration.ofSeconds(10))
                                .build());
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        if (!accessKey.isBlank() || !secretKey.isBlank()) {
            if (accessKey.isBlank() || secretKey.isBlank()) {
                throw new IllegalArgumentException(
                        "Both SQS access-key and secret-key must be provided together.");
            }
            builder.credentialsProvider(
                    StaticCredentialsProvider
                            .create(AwsBasicCredentials.create(accessKey, secretKey)));
        } else {
            builder.credentialsProvider(DefaultCredentialsProvider.create());
        }
        return builder.build();
    }

    @Bean
    public WorkflowSqsSettings workflowSqsSettings(
            @Value("${pricing.workflow.sqs.queue-url}") String queueUrl,
            @Value("${pricing.workflow.sqs.poll-interval-ms:1000}") long pollIntervalMillis,
            @Value("${pricing.workflow.sqs.visibility-timeout-seconds:60}") int visibilityTimeout,
            @Value("${pricing.workflow.sqs.max-messages:10}") int maxMessages,
            @Value("${pricing.workflow.sqs.publisher-max-attempts:5}") int publisherMaxAttempts,
            @Value("${pricing.workflow.sqs.retry-base-delay-ms:1000}") long retryBaseDelayMillis,
            @Value("${pricing.workflow.sqs.retry-max-delay-ms:60000}") long retryMaxDelayMillis,
            @Value("${pricing.workflow.sqs.lease-duration-seconds:30}") long leaseDurationSeconds) {
        return new WorkflowSqsSettings(queueUrl, pollIntervalMillis, visibilityTimeout, maxMessages,
                publisherMaxAttempts, retryBaseDelayMillis, retryMaxDelayMillis,
                leaseDurationSeconds);
    }

    public record WorkflowSqsSettings(String queueUrl, long pollIntervalMillis,
            int visibilityTimeoutSeconds, int maxMessages, int publisherMaxAttempts,
            long retryBaseDelayMillis, long retryMaxDelayMillis, long leaseDurationSeconds) {

        public WorkflowSqsSettings {
            Objects.requireNonNull(queueUrl, "queueUrl must not be null");
            if (queueUrl.isBlank()) {
                throw new IllegalArgumentException("SQS queue URL must not be blank.");
            }
            if (pollIntervalMillis < 1 || visibilityTimeoutSeconds < 1 || maxMessages < 1
                    || maxMessages > 10 || publisherMaxAttempts < 1 || retryBaseDelayMillis < 1
                    || retryMaxDelayMillis < retryBaseDelayMillis || leaseDurationSeconds <= 10) {
                throw new IllegalArgumentException("SQS workflow settings are invalid.");
            }
        }
    }
}
