package com.lab.pricing.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lab.pricing.api.PricingCalculationResult;
import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.pricing.NewPricingService;
import com.lab.pricing.persistence.PricingEngineClient;
import com.lab.pricing.persistence.PricingPersistenceApplication;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.awaitility.Awaitility;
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
                "pricing.workflow.sqs.visibility-timeout-seconds=1",
                "pricing.workflow.sqs.max-receive-count=3",
                "pricing.workflow.sqs.max-messages=5",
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
    @MockitoBean
    private PricingEngineClient pricingEngineClient;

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
        registry.add(
                "pricing.workflow.sqs.dead-letter-queue-url",
                () -> queues().deadLetterQueueUrl());
    }

    @Test
    void publishesExecutesAndDeduplicatesAWorkflowMessage() throws Exception {
        OrderContext order = order("sqs-order");
        PricingCalculationResult result = calculationResult(order);
        when(pricingEngineClient.calculate(any(OrderContext.class))).thenReturn(result);

        JsonNode accepted = submit("tenant-sqs", "sqs-request", order);
        UUID executionId = UUID.fromString(accepted.path("executionId").asText());
        awaitStatus(executionId, "SUCCEEDED");

        UUID resultId = resultId(executionId);
        assertNotNull(resultId);
        assertEquals(1, countForOrder("sqs-order"));
        assertEquals(1, inboxCount(executionId));
        assertEquals("PUBLISHED", outboxStatus(executionId));

        String outboxPayload = outboxPayload(executionId);
        sqsClient().sendMessage(
                SendMessageRequest.builder().queueUrl(queues().workQueueUrl())
                        .messageBody(outboxPayload).build());
        awaitQueueDrain(queues().workQueueUrl());

        assertEquals(1, countForOrder("sqs-order"));
        assertEquals(1, inboxCount(executionId));
        verify(pricingEngineClient, times(1)).calculate(any(OrderContext.class));
    }

    @Test
    void redrivesRepeatedHandlerFailuresAndMarksTheWorkflowDeadLettered() throws Exception {
        OrderContext order = order("sqs-failure-order");
        doThrow(new IllegalStateException("Pricing engine unavailable.")).when(pricingEngineClient)
                .calculate(any(OrderContext.class));

        JsonNode accepted = submit("tenant-sqs", "sqs-failure", order);
        UUID executionId = UUID.fromString(accepted.path("executionId").asText());
        awaitStatus(executionId, "DEAD_LETTERED");

        assertEquals("DELIVERY_EXHAUSTED", failureCode(executionId));
        assertEquals(0, inboxCount(executionId));
        assertEquals(0, countForOrder("sqs-failure-order"));
        awaitQueueDrain(queues().deadLetterQueueUrl());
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
        Awaitility.await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertEquals(expected, workflowStatus(executionId)));
    }

    private void awaitQueueDrain(String queueUrl) {
        Awaitility.await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertEquals(0, approximateMessages(queueUrl)));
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

    private UUID resultId(UUID executionId) {
        return jdbcTemplate.queryForObject(
                "SELECT result_calculation_id FROM workflow_execution WHERE execution_id = ?",
                UUID.class,
                executionId);
    }

    private String outboxStatus(UUID executionId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM workflow_outbox WHERE execution_id = ?",
                String.class,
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
        return Integer.parseInt(
                sqsClient()
                        .getQueueAttributes(
                                GetQueueAttributesRequest.builder().queueUrl(queueUrl)
                                        .attributeNames(
                                                QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES)
                                        .build())
                        .attributes().get(QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES));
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
                        "{\"deadLetterTargetArn\":\"%s\",\"maxReceiveCount\":\"3\"}"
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
