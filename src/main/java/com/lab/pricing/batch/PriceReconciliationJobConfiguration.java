package com.lab.pricing.batch;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.shadow.ShadowComparator;
import javax.sql.DataSource;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.batch.infrastructure.item.database.JdbcCursorItemReader;
import org.springframework.batch.infrastructure.item.database.builder.JdbcCursorItemReaderBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
public class PriceReconciliationJobConfiguration {

    private static final String READ_PENDING_CANDIDATES = """
            SELECT id, source_version, order_id, bucket, currency_code,
                legacy_base, legacy_discount, legacy_tax, legacy_fx_rate,
                legacy_total, legacy_rounding_mode, legacy_rule_version,
                next_base, next_discount, next_tax, next_fx_rate,
                next_total, next_rounding_mode, next_rule_version,
                legacy_input_anomaly, anomaly_note
            FROM price_reconciliation_candidate
            WHERE bucket = ?
            ORDER BY id, source_version
            """;

    @Bean
    public ShadowComparator shadowComparator() {
        return new ShadowComparator();
    }

    @Bean
    @StepScope
    public JdbcCursorItemReader<PriceReconciliationCandidate> priceReconciliationReader(
            DataSource dataSource,
            @Value("#{jobParameters['bucket']}") String bucketName) {
        Bucket bucket = Bucket.valueOf(bucketName);
        return new JdbcCursorItemReaderBuilder<PriceReconciliationCandidate>()
                .name("priceReconciliationReader").dataSource(dataSource)
                .sql(READ_PENDING_CANDIDATES)
                .preparedStatementSetter(statement -> statement.setString(1, bucket.name()))
                .rowMapper(candidateRowMapper()).saveState(true).build();
    }

    @Bean
    public Step priceReconciliationStep(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            JdbcCursorItemReader<PriceReconciliationCandidate> priceReconciliationReader,
            ItemProcessor<PriceReconciliationCandidate, PriceReconciliationResult> processor,
            PriceReconciliationItemWriter writer) {
        return new StepBuilder("priceReconciliationStep", jobRepository)
                .<PriceReconciliationCandidate, PriceReconciliationResult>chunk(100)
                .transactionManager(transactionManager).reader(priceReconciliationReader)
                .processor(processor).writer(writer).build();
    }

    @Bean
    public Job priceReconciliationJob(JobRepository jobRepository, Step priceReconciliationStep) {
        return new JobBuilder("priceReconciliationJob", jobRepository)
                .start(priceReconciliationStep).build();
    }

    private RowMapper<PriceReconciliationCandidate> candidateRowMapper() {
        return (resultSet, rowNumber) -> new PriceReconciliationCandidate(
                resultSet.getObject("id", java.util.UUID.class),
                resultSet.getLong("source_version"), resultSet.getString("order_id"),
                Bucket.valueOf(resultSet.getString("bucket")), resultSet.getString("currency_code"),
                priceSide(resultSet, "legacy"), priceSide(resultSet, "next"),
                resultSet.getBoolean("legacy_input_anomaly"), resultSet.getString("anomaly_note"));
    }

    private PriceReconciliationCandidate.PriceSide priceSide(
            java.sql.ResultSet resultSet,
            String prefix) throws java.sql.SQLException {
        return new PriceReconciliationCandidate.PriceSide(resultSet.getBigDecimal(prefix + "_base"),
                resultSet.getBigDecimal(prefix + "_discount"),
                resultSet.getBigDecimal(prefix + "_tax"),
                resultSet.getBigDecimal(prefix + "_fx_rate"),
                resultSet.getBigDecimal(prefix + "_total"),
                java.math.RoundingMode.valueOf(resultSet.getString(prefix + "_rounding_mode")),
                resultSet.getString(prefix + "_rule_version"));
    }
}
