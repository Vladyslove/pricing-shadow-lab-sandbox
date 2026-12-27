package com.lab.pricing.workflow;

import com.lab.platform.workflow.WorkflowExecution;
import com.lab.platform.workflow.WorkflowStatus;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
                   updated_at, next_attempt_at, last_failure_code, result_reference,
                   lease_until
            FROM workflow_execution
            WHERE tenant_id = :tenantId AND idempotency_key = :idempotencyKey
            """;

    private static final String FIND_BY_EXECUTION_ID = """
            SELECT execution_id, tenant_id, idempotency_key, workflow_type, schema_version,
                   payload_fingerprint, status, attempt_count, max_attempts, created_at,
                   updated_at, next_attempt_at, last_failure_code, result_reference,
                   lease_until
            FROM workflow_execution
            WHERE tenant_id = :tenantId AND execution_id = :executionId
            """;

    private static final String FIND_FOR_UPDATE = """
            SELECT execution_id, tenant_id, idempotency_key, workflow_type, schema_version,
                   payload_fingerprint, status, attempt_count, max_attempts, created_at,
                   updated_at, next_attempt_at, last_failure_code, result_reference,
                   lease_until
            FROM workflow_execution
            WHERE tenant_id = :tenantId AND execution_id = :executionId
            FOR UPDATE
            """;

    private static final String COMPLETE = """
            UPDATE workflow_execution
            SET status = 'SUCCEEDED',
                attempt_count = :attemptCount,
                updated_at = :now,
                next_attempt_at = NULL,
                lease_until = NULL,
                result_reference = :resultReference
            WHERE tenant_id = :tenantId
              AND execution_id = :executionId
              AND status = 'RUNNING'
              AND attempt_count = :attemptCount
            """;

    private static final String UPDATE_STATE = """
            UPDATE workflow_execution
            SET status = :status,
                attempt_count = :attemptCount,
                updated_at = :updatedAt,
                next_attempt_at = :nextAttemptAt,
                last_failure_code = :lastFailureCode,
                lease_until = :leaseUntil
            WHERE tenant_id = :tenantId
              AND execution_id = :executionId
              AND status = :expectedStatus
              AND attempt_count = :expectedAttemptCount
            """;

    private static final String DEAD_LETTER = """
            UPDATE workflow_execution
            SET status = 'DEAD_LETTERED',
                attempt_count = max_attempts,
                updated_at = :now,
                next_attempt_at = NULL,
                lease_until = NULL,
                last_failure_code = :failureCode
            WHERE tenant_id = :tenantId
              AND execution_id = :executionId
              AND status IN ('ACCEPTED', 'RUNNING', 'RETRY_WAIT')
            """;

    private static final RowMapper<PersistedWorkflowExecution> ROW_MAPPER =
            (resultSet, rowNumber) -> {
                Timestamp nextAttempt = resultSet.getTimestamp("next_attempt_at");
                Timestamp leaseUntil = resultSet.getTimestamp("lease_until");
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
                        resultSet.getString("payload_fingerprint"),
                        resultSet.getObject("result_reference", UUID.class),
                        leaseUntil == null ? null : leaseUntil.toInstant(), execution);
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
                                offsetDateTime(execution.nextAttemptAt()),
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

    public Optional<PersistedWorkflowExecution> lockByTenantAndExecutionId(
            String tenantId,
            UUID executionId) {
        return jdbcTemplate.query(
                FIND_FOR_UPDATE,
                new MapSqlParameterSource().addValue("tenantId", tenantId)
                        .addValue("executionId", executionId),
                ROW_MAPPER).stream().findFirst();
    }

    public int complete(
            String tenantId,
            UUID executionId,
            int attemptCount,
            UUID resultReference,
            Instant completedAt) {
        return jdbcTemplate.update(
                COMPLETE,
                new MapSqlParameterSource().addValue("tenantId", tenantId)
                        .addValue("executionId", executionId).addValue("attemptCount", attemptCount)
                        .addValue("resultReference", resultReference)
                        .addValue("now", Timestamp.from(completedAt)));
    }

    public int updateState(
            String tenantId,
            UUID executionId,
            WorkflowStatus expectedStatus,
            int expectedAttemptCount,
            WorkflowExecution execution,
            Instant leaseUntil) {
        Objects.requireNonNull(execution, "execution must not be null");
        return jdbcTemplate.update(
                UPDATE_STATE,
                new MapSqlParameterSource().addValue("tenantId", tenantId)
                        .addValue("executionId", executionId)
                        .addValue("expectedStatus", expectedStatus.name())
                        .addValue("expectedAttemptCount", expectedAttemptCount)
                        .addValue("status", execution.status().name())
                        .addValue("attemptCount", execution.attemptCount())
                        .addValue("updatedAt", Timestamp.from(execution.updatedAt()))
                        .addValue(
                                "nextAttemptAt",
                                offsetDateTime(execution.nextAttemptAt()),
                                Types.TIMESTAMP_WITH_TIMEZONE)
                        .addValue("lastFailureCode", execution.lastFailureCode(), Types.VARCHAR)
                        .addValue(
                                "leaseUntil",
                                offsetDateTime(leaseUntil),
                                Types.TIMESTAMP_WITH_TIMEZONE));
    }

    public int deadLetter(String tenantId, UUID executionId, String failureCode, Instant failedAt) {
        return jdbcTemplate.update(
                DEAD_LETTER,
                new MapSqlParameterSource().addValue("tenantId", tenantId)
                        .addValue("executionId", executionId).addValue("failureCode", failureCode)
                        .addValue("now", Timestamp.from(failedAt)));
    }

    private static OffsetDateTime offsetDateTime(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
