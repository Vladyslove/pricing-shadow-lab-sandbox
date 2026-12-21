package com.lab.pricing.events;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PriceUpdateRepository {

    private static final String VERSIONED_UPSERT = """
            INSERT INTO product_price (
                sku, price_amount, currency_code, version, event_id, updated_at
            ) VALUES (
                :sku, :amount, :currency, :version, :eventId, :updatedAt
            )
            ON CONFLICT (sku) DO UPDATE SET
                price_amount = EXCLUDED.price_amount,
                currency_code = EXCLUDED.currency_code,
                version = EXCLUDED.version,
                event_id = EXCLUDED.event_id,
                updated_at = EXCLUDED.updated_at
            WHERE EXCLUDED.version > product_price.version
            """;

    private static final String SELECT_CURRENT = """
            SELECT sku, price_amount, currency_code, version, event_id, updated_at
            FROM product_price
            WHERE sku = :sku
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public PriceUpdateRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
    }

    public int upsert(PriceUpdateEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        MapSqlParameterSource parameters =
                new MapSqlParameterSource().addValue("sku", event.sku())
                        .addValue("amount", event.amount())
                        .addValue("currency", event.currencyCode())
                        .addValue("version", event.version()).addValue("eventId", event.eventId())
                        .addValue("updatedAt", Timestamp.from(event.occurredAt()));
        return jdbcTemplate.update(VERSIONED_UPSERT, parameters);
    }

    public Optional<ProductPrice> findCurrent(String sku) {
        Objects.requireNonNull(sku, "sku must not be null");
        return jdbcTemplate
                .query(
                        SELECT_CURRENT,
                        Map.of("sku", sku),
                        (resultSet, rowNumber) -> new ProductPrice(resultSet.getString("sku"),
                                resultSet.getBigDecimal("price_amount"),
                                resultSet.getString("currency_code"), resultSet.getLong("version"),
                                resultSet.getString("event_id"),
                                resultSet.getTimestamp("updated_at").toInstant()))
                .stream().findFirst();
    }

    public record ProductPrice(String sku, java.math.BigDecimal amount, String currencyCode,
            long version, String eventId, Instant updatedAt) {
    }
}
