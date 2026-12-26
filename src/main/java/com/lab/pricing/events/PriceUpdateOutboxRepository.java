package com.lab.pricing.events;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PriceUpdateOutboxRepository {

    private static final String INSERT = """
            INSERT INTO price_update_outbox (
                event_id, sku, payload, status, attempt_count, available_at, created_at,
                updated_at
            ) VALUES (
                :eventId, :sku, :payload, 'PENDING', 0, :now, :now, :now
            )
            """;

    private static final String MOVE_EXHAUSTED_LEASES = """
            UPDATE price_update_outbox
            SET status = 'DEAD_LETTERED',
                lease_until = NULL,
                last_error = COALESCE(last_error, 'Lease expired after the final attempt.'),
                updated_at = :now
            WHERE status = 'IN_FLIGHT'
              AND lease_until <= :now
              AND attempt_count >= :maxAttempts
            """;

    private static final String CLAIM_DUE = """
            WITH claimable AS (
                SELECT event_id
                FROM price_update_outbox
                WHERE (
                    (status = 'PENDING' AND available_at <= :now)
                    OR (status = 'IN_FLIGHT' AND lease_until <= :now)
                )
                  AND attempt_count < :maxAttempts
                ORDER BY created_at, event_id
                LIMIT :batchSize
                FOR UPDATE SKIP LOCKED
            )
            UPDATE price_update_outbox AS outbox
            SET status = 'IN_FLIGHT',
                attempt_count = outbox.attempt_count + 1,
                lease_until = :leaseUntil,
                updated_at = :now
            FROM claimable
            WHERE outbox.event_id = claimable.event_id
            RETURNING outbox.event_id, outbox.payload, outbox.attempt_count
            """;

    private static final String MARK_PUBLISHED = """
            UPDATE price_update_outbox
            SET status = 'PUBLISHED',
                lease_until = NULL,
                published_at = :now,
                last_error = NULL,
                updated_at = :now
            WHERE event_id = :eventId
              AND status = 'IN_FLIGHT'
              AND attempt_count = :attemptCount
            """;

    private static final String MARK_FAILED = """
            UPDATE price_update_outbox
            SET status = :status,
                available_at = :availableAt,
                lease_until = NULL,
                last_error = :error,
                updated_at = :now
            WHERE event_id = :eventId
              AND status = 'IN_FLIGHT'
              AND attempt_count = :attemptCount
            """;

    private static final String REPLAY_DEAD_LETTER = """
            UPDATE price_update_outbox
            SET status = 'PENDING',
                attempt_count = 0,
                available_at = :now,
                lease_until = NULL,
                published_at = NULL,
                last_error = NULL,
                updated_at = :now
            WHERE event_id = :eventId
              AND status = 'DEAD_LETTERED'
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public PriceUpdateOutboxRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
    }

    public void enqueue(PriceUpdateEvent event, byte[] payload, Instant createdAt) {
        Objects.requireNonNull(event, "event must not be null");
        Objects.requireNonNull(payload, "payload must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        MapSqlParameterSource parameters =
                new MapSqlParameterSource().addValue("eventId", event.eventId())
                        .addValue("sku", event.sku()).addValue("payload", payload)
                        .addValue("now", Timestamp.from(createdAt));
        jdbcTemplate.update(INSERT, parameters);
    }

    @Transactional
    public List<PriceUpdateOutboxRecord> claimDue(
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
                (resultSet, rowNumber) -> new PriceUpdateOutboxRecord(
                        resultSet.getString("event_id"), resultSet.getBytes("payload"),
                        resultSet.getInt("attempt_count")));
    }

    public int markPublished(String eventId, int attemptCount, Instant publishedAt) {
        return jdbcTemplate.update(
                MARK_PUBLISHED,
                new MapSqlParameterSource().addValue("eventId", eventId)
                        .addValue("attemptCount", attemptCount)
                        .addValue("now", Timestamp.from(publishedAt)));
    }

    public int markFailed(
            String eventId,
            int attemptCount,
            String error,
            Instant now,
            Instant availableAt,
            boolean deadLettered) {
        String status = deadLettered ? "DEAD_LETTERED" : "PENDING";
        return jdbcTemplate.update(
                MARK_FAILED,
                new MapSqlParameterSource().addValue("eventId", eventId)
                        .addValue("attemptCount", attemptCount).addValue("status", status)
                        .addValue("error", error).addValue("now", Timestamp.from(now))
                        .addValue("availableAt", Timestamp.from(availableAt)));
    }

    public int replayDeadLetter(String eventId, Instant replayedAt) {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(replayedAt, "replayedAt must not be null");
        return jdbcTemplate.update(
                REPLAY_DEAD_LETTER,
                new MapSqlParameterSource().addValue("eventId", eventId)
                        .addValue("now", Timestamp.from(replayedAt)));
    }
}
