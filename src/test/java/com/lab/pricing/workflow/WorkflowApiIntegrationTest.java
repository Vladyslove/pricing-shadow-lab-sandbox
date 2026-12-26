package com.lab.pricing.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lab.pricing.persistence.PricingPersistenceApplication;
import jakarta.servlet.ServletException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = PricingPersistenceApplication.class)
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WorkflowApiIntegrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing")
                    .withUsername("pricing").withPassword("pricing");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void persistsWorkflowAndReplaysSameCanonicalPayload() throws Exception {
        String firstPayload = "{\"alpha\":1,\"beta\":{\"x\":true,\"y\":false}}";
        String replayPayload = "{\"beta\":{\"y\":false,\"x\":true},\"alpha\":1}";
        String firstRequest = submission("tenant-a", "request-1", firstPayload);
        String replayRequest = submission("tenant-a", "request-1", replayPayload);

        MvcResult first = submit(firstRequest).andExpect(status().isAccepted()).andReturn();
        JsonNode firstBody = objectMapper.readTree(first.getResponse().getContentAsString());
        String executionId = firstBody.path("executionId").asText();

        assertFalse(executionId.isBlank());
        assertEquals("ACCEPTED", firstBody.path("status").asText());
        assertFalse(firstBody.path("replayed").asBoolean());

        MvcResult replay = submit(replayRequest).andExpect(status().isAccepted()).andReturn();
        JsonNode replayBody = objectMapper.readTree(replay.getResponse().getContentAsString());

        assertEquals(executionId, replayBody.path("executionId").asText());
        assertTrue(replayBody.path("replayed").asBoolean());
        assertEquals(1, countExecutions("tenant-a", "request-1"));
        assertEquals(1, countOutboxEvents(executionId));
        JsonNode outboxPayload = readOutboxPayload(executionId);
        assertEquals("WORKFLOW_ACCEPTED", outboxEventType(executionId));
        assertEquals(executionId, outboxPayload.path("executionId").asText());
        assertEquals("tenant-a", outboxPayload.path("tenantId").asText());
        assertEquals("PRICE_RECALCULATION", outboxPayload.path("workflowType").asText());
        assertEquals(1, outboxPayload.path("schemaVersion").asInt());
        assertEquals("true", outboxPayload.path("payload").path("beta").path("x").asText());
    }

    @Test
    void scopesIdempotencyByTenantAndRejectsChangedPayload() throws Exception {
        String tenantA = submission("tenant-a", "same-key", "{\"orderId\":\"order-a\"}");
        String tenantB = submission("tenant-b", "same-key", "{\"orderId\":\"order-a\"}");

        MvcResult first = submit(tenantA).andExpect(status().isAccepted()).andReturn();
        MvcResult second = submit(tenantB).andExpect(status().isAccepted()).andReturn();
        String firstId = responseId(first);
        String secondId = responseId(second);

        assertNotEquals(firstId, secondId);
        submit(submission("tenant-a", "same-key", "{\"orderId\":\"order-b\"}"))
                .andExpect(status().isConflict());
        submit(
                submission(
                        "tenant-a",
                        "same-key",
                        "PRICE_RECALCULATION",
                        2,
                        "{\"orderId\":\"order-a\"}"))
                .andExpect(status().isConflict());
        submit(
                submission(
                        "tenant-a",
                        "same-key",
                        "INVOICE_RECALCULATION",
                        1,
                        "{\"orderId\":\"order-a\"}"))
                .andExpect(status().isConflict());
        assertEquals(1, countExecutions("tenant-a", "same-key"));
        assertEquals(1, countExecutions("tenant-b", "same-key"));
        assertEquals(1, countOutboxEvents(firstId));
        assertEquals(1, countOutboxEvents(secondId));
    }

    @Test
    void rejectsInvalidTenantSchemaVersionAndPayloadShape() throws Exception {
        submit(submission("", "invalid-tenant", "{\"orderId\":\"invalid\"}"))
                .andExpect(status().isBadRequest());
        submit(
                submission(
                        "tenant-invalid",
                        "invalid-version",
                        "PRICE_RECALCULATION",
                        0,
                        "{\"orderId\":\"invalid\"}"))
                .andExpect(status().isBadRequest());
        submit(submission("tenant-invalid", "invalid-payload", "PRICE_RECALCULATION", 1, "[]"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void statusLookupIsTenantScoped() throws Exception {
        MvcResult accepted =
                submit(submission("tenant-a", "status-key", "{\"orderId\":\"status-order\"}"))
                        .andExpect(status().isAccepted()).andReturn();
        String executionId = responseId(accepted);

        mockMvc.perform(
                get("/api/workflows/{executionId}", executionId).queryParam("tenantId", "tenant-a"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tenantId").value("tenant-a"))
                .andExpect(jsonPath("$.executionId").value(executionId))
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mockMvc.perform(
                get("/api/workflows/{executionId}", executionId).queryParam("tenantId", "tenant-b"))
                .andExpect(status().isNotFound());
    }

    @Test
    void concurrentIdenticalSubmissionsCreateOneExecutionAndOutboxEvent() throws Exception {
        String request =
                submission("tenant-concurrent", "same-key", "{\"orderId\":\"concurrent\"}");
        ExecutorService executor = Executors.newFixedThreadPool(8);
        List<Future<MvcResult>> futures = new ArrayList<>();

        try {
            for (int index = 0; index < 8; index++) {
                futures.add(executor.submit(() -> submit(request).andReturn()));
            }
            Set<String> executionIds = new HashSet<>();
            for (Future<MvcResult> future : futures) {
                MvcResult result = future.get(30, TimeUnit.SECONDS);
                assertEquals(202, result.getResponse().getStatus());
                executionIds.add(responseId(result));
            }

            assertEquals(1, executionIds.size());
            String executionId = executionIds.iterator().next();
            assertEquals(1, countExecutions("tenant-concurrent", "same-key"));
            assertEquals(1, countOutboxEvents(executionId));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rollsBackExecutionWhenOutboxInsertFails() {
        jdbcTemplate.execute("""
                ALTER TABLE workflow_outbox
                ADD CONSTRAINT ck_workflow_outbox_test_failure
                CHECK (payload ->> 'tenantId' <> 'tenant-failure')
                """);
        try {
            String request =
                    submission("tenant-failure", "rollback-key", "{\"orderId\":\"rollback\"}");
            assertThrows(ServletException.class, () -> submit(request));
            assertEquals(0, countExecutions("tenant-failure", "rollback-key"));
        } finally {
            jdbcTemplate.execute(
                    "ALTER TABLE workflow_outbox "
                            + "DROP CONSTRAINT ck_workflow_outbox_test_failure");
        }
    }

    private ResultActions submit(String request) throws Exception {
        return mockMvc.perform(
                post("/api/workflows").contentType(MediaType.APPLICATION_JSON).content(request));
    }

    private String submission(String tenantId, String idempotencyKey, String payload) {
        return submission(tenantId, idempotencyKey, "PRICE_RECALCULATION", 1, payload);
    }

    private String submission(
            String tenantId,
            String idempotencyKey,
            String workflowType,
            int schemaVersion,
            String payload) {
        return """
                {
                  "tenantId": "%s",
                  "idempotencyKey": "%s",
                  "workflowType": "%s",
                  "schemaVersion": %d,
                  "payload": %s
                }
                """.formatted(tenantId, idempotencyKey, workflowType, schemaVersion, payload);
    }

    private String responseId(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("executionId")
                .asText();
    }

    private int countExecutions(String tenantId, String idempotencyKey) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM workflow_execution "
                        + "WHERE tenant_id = ? AND idempotency_key = ?",
                Integer.class,
                tenantId,
                idempotencyKey);
    }

    private int countOutboxEvents(String executionId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM workflow_outbox WHERE execution_id = ?",
                Integer.class,
                UUID.fromString(executionId));
    }

    private String outboxEventType(String executionId) {
        return jdbcTemplate.queryForObject(
                "SELECT event_type FROM workflow_outbox WHERE execution_id = ?",
                String.class,
                UUID.fromString(executionId));
    }

    private JsonNode readOutboxPayload(String executionId) throws Exception {
        String payload =
                jdbcTemplate.queryForObject(
                        "SELECT payload::text FROM workflow_outbox WHERE execution_id = ?",
                        String.class,
                        UUID.fromString(executionId));
        return objectMapper.readTree(payload);
    }
}
