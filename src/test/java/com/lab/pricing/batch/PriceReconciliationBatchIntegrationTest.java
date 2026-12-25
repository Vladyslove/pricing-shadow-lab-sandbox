package com.lab.pricing.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.PriceBreakdown;
import com.lab.pricing.core.shadow.ShadowComparator;
import com.lab.pricing.persistence.PricingEngineClient;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = com.lab.pricing.persistence.PricingPersistenceApplication.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PriceReconciliationBatchIntegrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing")
                    .withUsername("pricing").withPassword("pricing");

    @Autowired
    private JobOperator jobOperator;

    @Autowired
    @Qualifier("priceReconciliationJob")
    private Job reconciliationJob;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private PricingEngineClient pricingEngineClient;

    @BeforeEach
    void configurePricingEngineStub() {
        when(pricingEngineClient.compareBreakdowns(any(), any(), anyList()))
                .thenAnswer(invocation -> {
                    PriceBreakdown legacy = invocation.getArgument(0);
                    PriceBreakdown next = invocation.getArgument(1);
                    List<String> anomalies = invocation.getArgument(2);
                    return new ShadowComparator().compareBreakdowns(legacy, next, anomalies);
                });
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void readsByBucketClassifiesDiffsAndMakesRerunsIdempotent() throws Exception {
        seedCandidates();

        JobExecution firstRun = launch("TOURS", 1);
        List<String> firstResults =
                jdbcTemplate.queryForList(
                        "SELECT diff_type FROM price_reconciliation_result ORDER BY diff_type",
                        String.class);

        JobExecution secondRun = launch("TOURS", 2);
        long resultCount =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM price_reconciliation_result",
                        Long.class);

        assertEquals(BatchStatus.COMPLETED, firstRun.getStatus());
        assertEquals(BatchStatus.COMPLETED, secondRun.getStatus());
        assertEquals(5, firstRun.getStepExecutions().iterator().next().getReadCount());
        assertEquals(
                List.of("DATA_DIRTINESS", "FX_SKEW", "LOGIC_BUG", "MATCH", "ROUNDING_DIFF"),
                firstResults);
        assertEquals(5, resultCount);
    }

    @Test
    void restartsFailedJobWithTheSameParametersAfterBadInputIsCorrected() throws Exception {
        CandidateValues candidate = candidate("restart", "12.00", "12.00", "1.00", "1.00", false);
        insertCandidate(candidate);
        jdbcTemplate.update("""
                UPDATE price_reconciliation_candidate
                SET legacy_rounding_mode = 'NOT_A_ROUNDING_MODE'
                WHERE id = ? AND source_version = 1
                """, candidate.id());
        JobParameters parameters =
                new JobParametersBuilder().addString("bucket", Bucket.TOURS.name())
                        .addLong("run.id", 9001L).toJobParameters();

        JobExecution failedRun = jobOperator.start(reconciliationJob, parameters);
        jdbcTemplate.update("""
                UPDATE price_reconciliation_candidate
                SET legacy_rounding_mode = 'HALF_UP'
                WHERE id = ? AND source_version = 1
                """, candidate.id());
        JobExecution restartedRun = jobOperator.start(reconciliationJob, parameters);

        assertEquals(BatchStatus.FAILED, failedRun.getStatus());
        assertEquals(BatchStatus.COMPLETED, restartedRun.getStatus());
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM price_reconciliation_result WHERE candidate_id = ?",
                        Long.class,
                        candidate.id()));
    }

    private void seedCandidates() {
        List<CandidateValues> candidates = new ArrayList<>();
        candidates.add(candidate("match", "100.00", "100.00", "1.00", "1.00", false));
        candidates.add(candidate("dirty", "100.00", "90.00", "1.00", "1.00", true));
        candidates.add(candidate("fx", "40.00", "42.00", "4.00", "4.20", false));
        candidates.add(candidate("rounding", "1000.00", "1000.01", "1.00", "1.00", false));
        candidates.add(candidate("logic", "0.00", "10.00", "1.00", "1.00", false));
        for (CandidateValues candidate : candidates) {
            insertCandidate(candidate);
        }
        insertCandidate(
                candidate("other-bucket", "20.00", "21.00", "1.00", "1.00", false)
                        .withBucket(Bucket.TICKETS));
    }

    private CandidateValues candidate(
            String orderSuffix,
            String legacyTotal,
            String nextTotal,
            String legacyFxRate,
            String nextFxRate,
            boolean dataAnomaly) {
        RoundingMode nextMode =
                "rounding".equals(orderSuffix) ? RoundingMode.HALF_EVEN : RoundingMode.HALF_UP;
        return new CandidateValues(UUID.randomUUID(), "batch-order-" + orderSuffix, Bucket.TOURS,
                legacyTotal, nextTotal, legacyFxRate, nextFxRate, nextMode, dataAnomaly);
    }

    private void insertCandidate(CandidateValues candidate) {
        jdbcTemplate.update(
                """
                        INSERT INTO price_reconciliation_candidate (
                            id, source_version, order_id, bucket, currency_code,
                            legacy_base, legacy_discount, legacy_tax, legacy_fx_rate, legacy_total,
                            legacy_rounding_mode, legacy_rule_version,
                            next_base, next_discount, next_tax, next_fx_rate, next_total,
                            next_rounding_mode, next_rule_version, legacy_input_anomaly,
                            anomaly_note
                        ) VALUES (?, 1, ?, ?, 'EUR', ?, 0, 0, ?, ?, 'HALF_UP', 'legacy-v1',
                                  ?, 0, 0, ?, ?, ?, 'pricing-v1', ?, ?)
                        """,
                candidate.id(),
                candidate.orderId(),
                candidate.bucket().name(),
                new BigDecimal(candidate.legacyTotal()),
                new BigDecimal(candidate.legacyFxRate()),
                new BigDecimal(candidate.legacyTotal()),
                new BigDecimal(candidate.nextTotal()),
                new BigDecimal(candidate.nextFxRate()),
                new BigDecimal(candidate.nextTotal()),
                candidate.nextMode().name(),
                candidate.dataAnomaly(),
                candidate.dataAnomaly() ? "legacy input flagged" : null);
    }

    private JobExecution launch(String bucket, long runId) throws Exception {
        JobParameters parameters =
                new JobParametersBuilder().addString("bucket", bucket).addLong("run.id", runId)
                        .toJobParameters();
        return jobOperator.start(reconciliationJob, parameters);
    }

    private record CandidateValues(UUID id, String orderId, Bucket bucket, String legacyTotal,
            String nextTotal, String legacyFxRate, String nextFxRate, RoundingMode nextMode,
            boolean dataAnomaly) {

        private CandidateValues withBucket(Bucket nextBucket) {
            return new CandidateValues(id, orderId, nextBucket, legacyTotal, nextTotal,
                    legacyFxRate, nextFxRate, nextMode, dataAnomaly);
        }
    }
}
