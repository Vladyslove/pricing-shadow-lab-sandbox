package com.lab.pricing.batch;

import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.Objects;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Component;

@Component
public class PriceReconciliationItemWriter implements ItemWriter<PriceReconciliationResult> {

    private static final String INSERT_RESULT = """
            INSERT INTO price_reconciliation_result (
                candidate_id, source_version, order_id, currency_code, diff_type,
                abs_delta, rel_delta, legacy_total, next_total, note, processed_at
            ) VALUES (
                :candidateId, :sourceVersion, :orderId, :currencyCode, :diffType,
                :absDelta, :relDelta, :legacyTotal, :nextTotal, :note, :processedAt
            )
            ON CONFLICT (candidate_id, source_version) DO NOTHING
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public PriceReconciliationItemWriter(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
    }

    @Override
    public void write(Chunk<? extends PriceReconciliationResult> chunk) {
        SqlParameterSource[] parameters =
                chunk.getItems().stream().map(this::parameters).toArray(SqlParameterSource[]::new);
        jdbcTemplate.batchUpdate(INSERT_RESULT, parameters);
    }

    private SqlParameterSource parameters(PriceReconciliationResult result) {
        return new MapSqlParameterSource().addValue("candidateId", result.candidateId())
                .addValue("sourceVersion", result.sourceVersion())
                .addValue("orderId", result.orderId())
                .addValue("currencyCode", result.currencyCode())
                .addValue("diffType", result.diffType().name())
                .addValue("absDelta", result.absDelta())
                .addValue("relDelta", result.relDelta().setScale(18, RoundingMode.HALF_UP))
                .addValue("legacyTotal", result.legacyTotal())
                .addValue("nextTotal", result.nextTotal()).addValue("note", result.note())
                .addValue("processedAt", Timestamp.from(result.processedAt()));
    }
}
