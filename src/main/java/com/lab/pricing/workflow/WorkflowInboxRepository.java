package com.lab.pricing.workflow;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class WorkflowInboxRepository {

    private static final String EXISTS = """
            SELECT COUNT(*)
            FROM workflow_inbox
            WHERE event_id = :eventId
            """;

    private static final String INSERT = """
            INSERT INTO workflow_inbox (event_id, execution_id, result_reference, processed_at)
            VALUES (:eventId, :executionId, :resultReference, :processedAt)
            ON CONFLICT (event_id) DO NOTHING
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public WorkflowInboxRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
    }

    public boolean isProcessed(UUID eventId) {
        return jdbcTemplate.queryForObject(
                EXISTS,
                new MapSqlParameterSource().addValue("eventId", eventId),
                Integer.class) == 1;
    }

    public boolean record(
            UUID eventId,
            UUID executionId,
            UUID resultReference,
            Instant processedAt) {
        int inserted =
                jdbcTemplate.update(
                        INSERT,
                        new MapSqlParameterSource().addValue("eventId", eventId)
                                .addValue("executionId", executionId)
                                .addValue("resultReference", resultReference)
                                .addValue("processedAt", Timestamp.from(processedAt)));
        return inserted == 1;
    }
}
