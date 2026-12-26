package com.lab.pricing.workflow;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class WorkflowOutboxRepository {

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
