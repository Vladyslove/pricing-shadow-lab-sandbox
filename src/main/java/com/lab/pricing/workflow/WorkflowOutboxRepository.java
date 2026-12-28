package com.lab.pricing.workflow;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class WorkflowOutboxRepository {

    private static final String MOVE_EXHAUSTED_LEASES = """
            UPDATE workflow_outbox
            SET status = 'DEAD_LETTERED',
                lease_until = NULL,
                last_error = COALESCE(last_error, 'Outbox lease expired after final attempt.')
            WHERE status = 'IN_FLIGHT'
              AND lease_until <= :now
              AND attempt_count >= :maxAttempts
            """;

    private static final String CLAIM_DUE = """
            WITH claimable AS (
                SELECT event_id
                FROM workflow_outbox
                WHERE (
                    (status = 'PENDING' AND available_at <= :now)
                    OR (status = 'IN_FLIGHT' AND lease_until <= :now)
                )
                  AND attempt_count < :maxAttempts
                ORDER BY created_at, event_id
                LIMIT :batchSize
                FOR UPDATE SKIP LOCKED
            )
            UPDATE workflow_outbox AS outbox
            SET status = 'IN_FLIGHT',
                attempt_count = outbox.attempt_count + 1,
                lease_until = :leaseUntil
            FROM claimable
            WHERE outbox.event_id = claimable.event_id
            RETURNING outbox.event_id, outbox.execution_id, outbox.payload::text AS payload,
                      outbox.attempt_count
            """;

    private static final String MARK_PUBLISHED = """
            UPDATE workflow_outbox
            SET status = 'PUBLISHED',
                lease_until = NULL,
                published_at = :now,
                last_error = NULL
            WHERE event_id = :eventId
              AND status = 'IN_FLIGHT'
              AND attempt_count = :attemptCount
            """;

    private static final String MARK_FAILED = """
            UPDATE workflow_outbox
            SET status = :status,
                available_at = :availableAt,
                lease_until = NULL,
                last_error = :error
            WHERE event_id = :eventId
              AND status = 'IN_FLIGHT'
              AND attempt_count = :attemptCount
            """;

    private static final String FIND_EVENT = """
            SELECT COUNT(*)
            FROM workflow_outbox
            WHERE event_id = :eventId
              AND execution_id = :executionId
              AND event_type = 'WORKFLOW_ACCEPTED'
            """;

    private static final String REPLAY_DEAD_LETTER = """
            UPDATE workflow_outbox
            SET status = 'PENDING',
                attempt_count = 0,
                available_at = :now,
                lease_until = NULL,
                published_at = NULL,
                last_error = NULL
            WHERE event_id = :eventId
              AND status = 'DEAD_LETTERED'
            """;

    private static final String INSERT = """
            INSERT INTO workflow_outbox (
                event_id, execution_id, event_type, payload, created_at
            ) VALUES (
                :eventId, :executionId, :eventType, CAST(:payload AS JSONB), :createdAt
            )
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public WorkflowOutboxRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
    }

    @Transactional
    public List<WorkflowOutboxRecord> claimDue(
            Instant now,
            Instant leaseUntil,
            int maxAttempts,
            int batchSize) {
        Objects.requireNonNull(now, "now must not be null");
        Objects.requireNonNull(leaseUntil, "leaseUntil must not be null");
        jdbcTemplate.update(
                MOVE_EXHAUSTED_LEASES,
                new MapSqlParameterSource().addValue("now", Timestamp.from(now))
                        .addValue("maxAttempts", maxAttempts));
        return jdbcTemplate.query(
                CLAIM_DUE,
                new MapSqlParameterSource().addValue("now", Timestamp.from(now))
                        .addValue("leaseUntil", Timestamp.from(leaseUntil))
                        .addValue("maxAttempts", maxAttempts).addValue("batchSize", batchSize),
                (resultSet, rowNumber) -> new WorkflowOutboxRecord(
                        resultSet.getObject("event_id", UUID.class),
                        resultSet.getObject("execution_id", UUID.class),
                        resultSet.getString("payload"), resultSet.getInt("attempt_count")));
    }

    public int markPublished(UUID eventId, int attemptCount, Instant publishedAt) {
        return jdbcTemplate.update(
                MARK_PUBLISHED,
                new MapSqlParameterSource().addValue("eventId", eventId)
                        .addValue("attemptCount", attemptCount)
                        .addValue("now", Timestamp.from(publishedAt)));
    }

    public int markFailed(
            UUID eventId,
            int attemptCount,
            String error,
            Instant availableAt,
            boolean deadLettered) {
        return jdbcTemplate.update(
                MARK_FAILED,
                new MapSqlParameterSource()
                        .addValue("status", deadLettered ? "DEAD_LETTERED" : "PENDING")
                        .addValue("availableAt", Timestamp.from(availableAt))
                        .addValue("error", error).addValue("eventId", eventId)
                        .addValue("attemptCount", attemptCount));
    }

    public boolean hasAcceptedEvent(UUID eventId, UUID executionId) {
        return jdbcTemplate.queryForObject(
                FIND_EVENT,
                new MapSqlParameterSource().addValue("eventId", eventId)
                        .addValue("executionId", executionId),
                Integer.class) == 1;
    }

    public int replayDeadLetter(UUID eventId, Instant replayedAt) {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(replayedAt, "replayedAt must not be null");
        return jdbcTemplate.update(
                REPLAY_DEAD_LETTER,
                new MapSqlParameterSource().addValue("eventId", eventId)
                        .addValue("now", Timestamp.from(replayedAt)));
    }

    public void enqueue(
            UUID eventId,
            UUID executionId,
            String eventType,
            String payload,
            Instant createdAt) {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(executionId, "executionId must not be null");
        Objects.requireNonNull(eventType, "eventType must not be null");
        Objects.requireNonNull(payload, "payload must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        jdbcTemplate.update(
                INSERT,
                new MapSqlParameterSource().addValue("eventId", eventId)
                        .addValue("executionId", executionId).addValue("eventType", eventType)
                        .addValue("payload", payload)
                        .addValue("createdAt", Timestamp.from(createdAt)));
    }
}
