package com.lab.pricing.workflow;

import com.lab.platform.workflow.WorkflowExecution;
import com.lab.platform.workflow.WorkflowStatus;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class WorkflowExecutionRepository {

    private static final String INSERT_IF_ABSENT = """
            INSERT INTO workflow_execution (
                execution_id, tenant_id, idempotency_key, workflow_type, schema_version,
                payload, payload_fingerprint, status, attempt_count, max_attempts,
                created_at, updated_at, next_attempt_at, last_failure_code
            ) VALUES (
                :executionId, :tenantId, :idempotencyKey, :workflowType, :schemaVersion,
                CAST(:payload AS JSONB), :payloadFingerprint, :status, :attemptCount,
                :maxAttempts, :createdAt, :updatedAt, :nextAttemptAt, :lastFailureCode
            )
            ON CONFLICT (tenant_id, idempotency_key) DO NOTHING
            RETURNING execution_id
            """;

    private static final String FIND_BY_IDEMPOTENCY_KEY = """
            SELECT execution_id, tenant_id, idempotency_key, workflow_type, schema_version,
                   payload_fingerprint, status, attempt_count, max_attempts, created_at,
                   updated_at, next_attempt_at, last_failure_code
            FROM workflow_execution
            WHERE tenant_id = :tenantId AND idempotency_key = :idempotencyKey
            """;

    private static final String FIND_BY_EXECUTION_ID = """
            SELECT execution_id, tenant_id, idempotency_key, workflow_type, schema_version,
                   payload_fingerprint, status, attempt_count, max_attempts, created_at,
                   updated_at, next_attempt_at, last_failure_code
            FROM workflow_execution
            WHERE tenant_id = :tenantId AND execution_id = :executionId
            """;

    private static final RowMapper<PersistedWorkflowExecution> ROW_MAPPER =
            (resultSet, rowNumber) -> {
                Timestamp nextAttempt = resultSet.getTimestamp("next_attempt_at");
                WorkflowExecution execution =
                        new WorkflowExecution(resultSet.getString("tenant_id"),
                                resultSet.getString("idempotency_key"),
                                WorkflowStatus.valueOf(resultSet.getString("status")),
                                resultSet.getInt("attempt_count"), resultSet.getInt("max_attempts"),
                                resultSet.getTimestamp("created_at").toInstant(),
                                resultSet.getTimestamp("updated_at").toInstant(),
                                nextAttempt == null ? null : nextAttempt.toInstant(),
                                resultSet.getString("last_failure_code"));
                return new PersistedWorkflowExecution(
                        resultSet.getObject("execution_id", UUID.class),
                        resultSet.getString("workflow_type"), resultSet.getInt("schema_version"),
                        resultSet.getString("payload_fingerprint"), execution);
            };

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public WorkflowExecutionRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
    }

    public boolean insertIfAbsent(
            UUID executionId,
            String workflowType,
            int schemaVersion,
            WorkflowPayloadFingerprint.CanonicalPayload payload,
            WorkflowExecution execution) {
        Objects.requireNonNull(executionId, "executionId must not be null");
        Objects.requireNonNull(payload, "payload must not be null");
        Objects.requireNonNull(execution, "execution must not be null");
        MapSqlParameterSource parameters =
                new MapSqlParameterSource().addValue("executionId", executionId)
                        .addValue("tenantId", execution.tenantId())
                        .addValue("idempotencyKey", execution.idempotencyKey())
                        .addValue("workflowType", workflowType)
                        .addValue("schemaVersion", schemaVersion)
                        .addValue("payload", payload.payloadJson())
                        .addValue("payloadFingerprint", payload.fingerprint())
                        .addValue("status", execution.status().name())
                        .addValue("attemptCount", execution.attemptCount())
                        .addValue("maxAttempts", execution.maxAttempts())
                        .addValue("createdAt", Timestamp.from(execution.createdAt()))
                        .addValue("updatedAt", Timestamp.from(execution.updatedAt()))
                        .addValue(
                                "nextAttemptAt",
                                timestamp(execution.nextAttemptAt()),
                                Types.TIMESTAMP_WITH_TIMEZONE)
                        .addValue("lastFailureCode", execution.lastFailureCode(), Types.VARCHAR);
        List<UUID> insertedIds =
                jdbcTemplate.query(
                        INSERT_IF_ABSENT,
                        parameters,
                        (resultSet, rowNumber) -> resultSet.getObject("execution_id", UUID.class));
        return !insertedIds.isEmpty();
    }

    public Optional<PersistedWorkflowExecution> findByTenantAndIdempotencyKey(
            String tenantId,
            String idempotencyKey) {
        return jdbcTemplate.query(
                FIND_BY_IDEMPOTENCY_KEY,
                new MapSqlParameterSource().addValue("tenantId", tenantId)
                        .addValue("idempotencyKey", idempotencyKey),
                ROW_MAPPER).stream().findFirst();
    }

    public Optional<PersistedWorkflowExecution> findByTenantAndExecutionId(
            String tenantId,
            UUID executionId) {
        return jdbcTemplate.query(
                FIND_BY_EXECUTION_ID,
                new MapSqlParameterSource().addValue("tenantId", tenantId)
                        .addValue("executionId", executionId),
                ROW_MAPPER).stream().findFirst();
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
