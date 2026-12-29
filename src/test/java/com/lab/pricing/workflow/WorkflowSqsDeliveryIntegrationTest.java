package com.lab.pricing.workflow;

import static org.mockito.Mockito.doAnswer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lab.pricing.api.PricingCalculationResult;
import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.pricing.NewPricingService;
import com.lab.pricing.persistence.PricingEngineClient;
import com.lab.pricing.persistence.PricingPersistenceApplication;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.CreateQueueRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesRequest;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        classes = PricingPersistenceApplication.class,
        properties = {
                "pricing.workflow.sqs.enabled=true",
                "pricing.workflow.sqs.poll-interval-ms=50",
                "pricing.workflow.sqs.visibility-timeout-seconds=15",
                "pricing.workflow.sqs.retry-base-delay-ms=1",
                "pricing.workflow.sqs.retry-max-delay-ms=10",
                "pricing.workflow.sqs.max-messages=5",
                "pricing.workflow.sqs.access-key=test",
                "pricing.workflow.sqs.secret-key=test",
                "pricing.workflow.telemetry.backlog-refresh-ms=1000",
                "pricing.kafka.enabled=false",
                "pricing.outbox.enabled=false"})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WorkflowSqsDeliveryIntegrationTest {

    private static final String QUEUE_NAME = "workflow-work";
    private static final String DEAD_LETTER_QUEUE_NAME = "workflow-work-dead";
    private static final LocalStackContainer SQS =
            new LocalStackContainer(DockerImageName.parse("localstack/localstack:3.8.1"))
                    .withServices(LocalStackContainer.Service.SQS);
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing")
                    .withUsername("pricing").withPassword("pricing");
    private static QueueUrls queueUrls;

    @Container
    private static final LocalStackContainer SQS_CONTAINER = SQS;
    @Container
    private static final PostgreSQLContainer<?> POSTGRES_CONTAINER = POSTGRES;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private MeterRegistry meterRegistry;
    @Autowired
    private ObservationRegistry observationRegistry;
    @Autowired
    private WorkflowOutboxReplayService outboxReplayService;
    @MockitoBean
    private PricingEngineClient pricingEngineClient;
    private final List<String> observedWorkflowOperations = new CopyOnWriteArrayList<>();

    @BeforeEach
    void captureWorkflowObservations() {
        observationRegistry.observationConfig()
                .observationHandler(new ObservationHandler<Observation.Context>() {
                    @Override
                    public boolean supportsContext(Observation.Context context) {
                        return true;
                    }

                    @Override
                    public void onStart(Observation.Context context) {
                        if (context.getName() != null
                                && context.getName().startsWith("pricing.workflow.")) {
                            observedWorkflowOperations.add(context.getName());
                        }
                    }
                });
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add(
                "pricing.workflow.sqs.endpoint",
                () -> SQS.getEndpointOverride(LocalStackContainer.Service.SQS).toString());
        registry.add("pricing.workflow.sqs.region", SQS::getRegion);
        registry.add("pricing.workflow.sqs.queue-url", () -> queues().workQueueUrl());
    }

    @Test
    void publishesExecutesAndDeduplicatesAWorkflowMessage() throws Exception {
        OrderContext order = order("sqs-order");
        PricingCalculationResult result = calculationResult(order);
        when(pricingEngineClient.calculate(any(OrderContext.class))).thenReturn(result);

        JsonNode accepted = submit("tenant-sqs", "sqs-request", order);
        UUID executionId = UUID.fromString(accepted.path("executionId").asText());
        JsonNode event = objectMapper.readTree(outboxPayload(executionId));
        String storedFingerprint =
                jdbcTemplate.queryForObject(
                        "SELECT payload_fingerprint FROM workflow_execution WHERE execution_id = ?",
                        String.class,
                        executionId);
        assertEquals(storedFingerprint, event.path("payloadFingerprint").asText());
        assertEquals(
                storedFingerprint,
                new WorkflowPayloadFingerprint(objectMapper).canonicalize(
                        event.path("workflowType").asText(),
                        event.path("schemaVersion").asInt(),
                        event.path("payload")).fingerprint());
        awaitStatus(executionId, "SUCCEEDED");

        UUID resultId = resultReference(executionId);
        assertNotNull(resultId);
        mockMvc.perform(
                get("/api/workflows/{executionId}", executionId)
                        .queryParam("tenantId", "tenant-sqs"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.resultReference").value(resultId.toString()));
        assertEquals(1, countForOrder("sqs-order"));
        assertEquals(1, inboxCount(executionId));
        assertEquals("PUBLISHED", outboxStatus(executionId));
        awaitCounter("pricing.workflow.deliveries", "outcome", "succeeded", 1);
        awaitTimer("pricing.workflow.queue.age", null, null);
        awaitTimer("pricing.workflow.processing.duration", "outcome", "succeeded");
        awaitTimer("pricing.workflow.outbox.publish", "outcome", "published");
        assertTrue(observedWorkflowOperations.contains("pricing.workflow.delivery.operation"));
        assertNoWorkflowIdentifierTags();
        String prometheus =
                mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isOk()).andReturn()
                        .getResponse().getContentAsString();
        assertTrue(prometheus.contains("pricing_workflow_deliveries_total"));

        String outboxPayload = outboxPayload(executionId);
        sqsClient().sendMessage(
                SendMessageRequest.builder().queueUrl(queues().workQueueUrl())
                        .messageBody(outboxPayload).build());
        awaitQueueDrain(queues().workQueueUrl());

        UUID eventId =
                UUID.fromString(objectMapper.readTree(outboxPayload).path("eventId").asText());
        jdbcTemplate.update("""
                UPDATE workflow_outbox
                SET status = 'DEAD_LETTERED', attempt_count = 3,
                    published_at = NULL, last_error = 'SQS_SEND_FAILED'
                WHERE event_id = ?
                """, eventId);
        assertTrue(outboxReplayService.replay(eventId));
        awaitOutboxStatus(executionId, "PUBLISHED");
        awaitQueueDrain(queues().workQueueUrl());

        assertEquals(1, countForOrder("sqs-order"));
        assertEquals(1, inboxCount(executionId));
        verify(pricingEngineClient, times(1)).calculate(any(OrderContext.class));
    }

    @Test
    void redrivesRepeatedHandlerFailuresAndMarksTheWorkflowDeadLettered() throws Exception {
        OrderContext order = order("sqs-failure-order");
        CountDownLatch handlerStarted = new CountDownLatch(1);
        CountDownLatch allowHandlerFailure = new CountDownLatch(1);
        doAnswer(invocation -> {
            handlerStarted.countDown();
            try {
                if (!allowHandlerFailure.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to fail the test handler.");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Test handler was interrupted.", exception);
            }
            throw new IllegalStateException("Pricing engine unavailable.");
        }).when(pricingEngineClient).calculate(any(OrderContext.class));

        JsonNode accepted = submit("tenant-sqs", "sqs-failure", order);
        UUID executionId = UUID.fromString(accepted.path("executionId").asText());
        try {
            assertTrue(handlerStarted.await(10, TimeUnit.SECONDS));
            int updated = jdbcTemplate.update("""
                    UPDATE workflow_execution
                    SET updated_at = CURRENT_TIMESTAMP + INTERVAL '1 second'
                    WHERE execution_id = ? AND status = 'RUNNING'
                    """, executionId);
            assertEquals(1, updated);
        } finally {
            allowHandlerFailure.countDown();
        }
        awaitStatus(executionId, "DEAD_LETTERED");

        assertEquals("WORKFLOW_HANDLER_FAILED", failureCode(executionId));
        assertEquals(0, inboxCount(executionId));
        assertEquals(0, countForOrder("sqs-failure-order"));
        awaitApproximateMessages(queues().deadLetterQueueUrl(), 1);
        awaitCounter("pricing.workflow.deliveries", "outcome", "dead_lettered", 1);
        awaitGauge("pricing.workflow.backlog.dead_lettered_executions", 1.0);
        assertNoWorkflowIdentifierTags();
    }

    private void awaitCounter(String name, String tagKey, String tagValue, double expected) {
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            double count = meterRegistry.find(name).tag(tagKey, tagValue).counter().count();
            assertEquals(expected, count);
        });
    }

    private void awaitTimer(String name, String tagKey, String tagValue) {
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            var search = meterRegistry.find(name);
            if (tagKey != null) {
                search = search.tag(tagKey, tagValue);
            }
            assertTrue(search.timer().count() > 0);
        });
    }

    private void awaitGauge(String name, double expected) {
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(
                () -> assertEquals(expected, meterRegistry.find(name).gauge().value()));
    }

    private void assertNoWorkflowIdentifierTags() {
        Set<String> forbiddenTags =
                Set.of(
                        "tenantId",
                        "executionId",
                        "eventId",
                        "workflowType",
                        "idempotencyKey",
                        "orderId",
                        "payload");
        List<Meter> workflowMeters =
                meterRegistry.getMeters().stream()
                        .filter(meter -> meter.getId().getName().startsWith("pricing.workflow."))
                        .toList();
        assertTrue(!workflowMeters.isEmpty());
        for (Meter meter : workflowMeters) {
            assertTrue(
                    meter.getId().getTags().stream()
                            .noneMatch(tag -> forbiddenTags.contains(tag.getKey())));
        }
    }

    private JsonNode submit(String tenantId, String idempotencyKey, OrderContext order)
            throws Exception {
        JsonNode payload = objectMapper.valueToTree(order);
        String body =
                objectMapper.writeValueAsString(
                        Map.of(
                                "tenantId",
                                tenantId,
                                "idempotencyKey",
                                idempotencyKey,
                                "workflowType",
                                "PRICE_RECALCULATION",
                                "schemaVersion",
                                1,
                                "payload",
                                payload));
        String response =
                mockMvc.perform(
                        post("/api/workflows").contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andExpect(status().isAccepted()).andReturn().getResponse()
                        .getContentAsString();
        return objectMapper.readTree(response);
    }

    private PricingCalculationResult calculationResult(OrderContext inputs) {
        NewPricingService.PricingResult result = new NewPricingService().price(inputs);
        return new PricingCalculationResult(result.breakdown(), result.auditRecord());
    }

    private OrderContext order(String orderId) {
        Currency eur = Currency.getInstance("EUR");
        return new OrderContext(orderId, Bucket.TOURS, List.of(
                new OrderItem("workflow-tour", new Money(new BigDecimal("19.00"), eur), 1, true)),
                BigDecimal.ZERO, null, BigDecimal.ZERO, false, null, eur);
    }

    private void awaitStatus(UUID executionId, String expected) {
        Awaitility.await().atMost(Duration.ofSeconds(30)).untilAsserted(
                () -> assertEquals(
                        expected,
                        workflowStatus(executionId),
                        () -> "failureCode=" + failureCode(executionId) + ", outbox="
                                + outboxStatus(executionId) + ", attempts="
                                + outboxAttempts(executionId) + ", visible="
                                + approximateMessages(queues().workQueueUrl()) + ", inFlight="
                                + approximateNotVisibleMessages(queues().workQueueUrl())));
    }

    private void awaitQueueDrain(String queueUrl) {
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(0, approximateMessages(queueUrl));
            assertEquals(0, approximateNotVisibleMessages(queueUrl));
        });
    }

    private void awaitOutboxStatus(UUID executionId, String expected) {
        Awaitility.await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertEquals(expected, outboxStatus(executionId)));
    }

    private void awaitApproximateMessages(String queueUrl, int expectedCount) {
        Awaitility.await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertEquals(expectedCount, approximateMessages(queueUrl)));
    }

    private String workflowStatus(UUID executionId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM workflow_execution WHERE execution_id = ?",
                String.class,
                executionId);
    }

    private String failureCode(UUID executionId) {
        return jdbcTemplate.queryForObject(
                "SELECT last_failure_code FROM workflow_execution WHERE execution_id = ?",
                String.class,
                executionId);
    }

    private UUID resultReference(UUID executionId) {
        return jdbcTemplate.queryForObject(
                "SELECT result_reference FROM workflow_execution WHERE execution_id = ?",
                UUID.class,
                executionId);
    }

    private String outboxStatus(UUID executionId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM workflow_outbox WHERE execution_id = ?",
                String.class,
                executionId);
    }

    private int outboxAttempts(UUID executionId) {
        return jdbcTemplate.queryForObject(
                "SELECT attempt_count FROM workflow_outbox WHERE execution_id = ?",
                Integer.class,
                executionId);
    }

    private String outboxPayload(UUID executionId) {
        return jdbcTemplate.queryForObject(
                "SELECT payload::text FROM workflow_outbox WHERE execution_id = ?",
                String.class,
                executionId);
    }

    private int inboxCount(UUID executionId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM workflow_inbox WHERE execution_id = ?",
                Integer.class,
                executionId);
    }

    private int countForOrder(String orderId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM price_calculation WHERE order_id = ?",
                Integer.class,
                orderId);
    }

    private int approximateMessages(String queueUrl) {
        return queueAttributeCount(queueUrl, QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES);
    }

    private int approximateNotVisibleMessages(String queueUrl) {
        return queueAttributeCount(
                queueUrl,
                QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES_NOT_VISIBLE);
    }

    private int queueAttributeCount(String queueUrl, QueueAttributeName attributeName) {
        return Integer.parseInt(
                sqsClient()
                        .getQueueAttributes(
                                GetQueueAttributesRequest.builder().queueUrl(queueUrl)
                                        .attributeNames(attributeName).build())
                        .attributes().get(attributeName));
    }

    private static synchronized QueueUrls queues() {
        if (queueUrls == null) {
            SQS.start();
            try (SqsClient client = sqsClient()) {
                String deadLetterUrl =
                        client.createQueue(
                                CreateQueueRequest.builder().queueName(DEAD_LETTER_QUEUE_NAME)
                                        .build())
                                .queueUrl();
                String deadLetterArn =
                        client.getQueueAttributes(
                                GetQueueAttributesRequest.builder().queueUrl(deadLetterUrl)
                                        .attributeNames(QueueAttributeName.QUEUE_ARN).build())
                                .attributes().get(QueueAttributeName.QUEUE_ARN);
                String redrivePolicy =
                        "{\"deadLetterTargetArn\":\"%s\",\"maxReceiveCount\":\"5\"}"
                                .formatted(deadLetterArn);
                String workUrl =
                        client.createQueue(
                                CreateQueueRequest.builder().queueName(QUEUE_NAME)
                                        .attributes(
                                                Map.of(
                                                        QueueAttributeName.REDRIVE_POLICY,
                                                        redrivePolicy,
                                                        QueueAttributeName.VISIBILITY_TIMEOUT,
                                                        "1"))
                                        .build())
                                .queueUrl();
                queueUrls = new QueueUrls(workUrl, deadLetterUrl);
            }
        }
        return queueUrls;
    }

    private static SqsClient sqsClient() {
        return SqsClient.builder()
                .endpointOverride(SQS.getEndpointOverride(LocalStackContainer.Service.SQS))
                .region(Region.of(SQS.getRegion()))
                .credentialsProvider(
                        StaticCredentialsProvider.create(
                                AwsBasicCredentials.create(SQS.getAccessKey(), SQS.getSecretKey())))
                .build();
    }

    private record QueueUrls(String workQueueUrl, String deadLetterQueueUrl) {
    }
}
