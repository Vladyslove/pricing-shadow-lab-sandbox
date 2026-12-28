package com.lab.pricing.workflow;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "pricing.workflow.sqs", name = "enabled", havingValue = "true")
public class WorkflowBacklogMetrics {

    private static final String EXECUTIONS = """
            SELECT
                COUNT(*) FILTER (WHERE status IN ('ACCEPTED', 'RETRY_WAIT')) AS pending,
                COUNT(*) FILTER (WHERE status = 'DEAD_LETTERED') AS dead_lettered,
                COALESCE(
                    EXTRACT(EPOCH FROM (
                        CURRENT_TIMESTAMP - MIN(created_at)
                            FILTER (WHERE status IN ('ACCEPTED', 'RETRY_WAIT'))
                    )),
                    0
                ) AS oldest_pending_age
            FROM workflow_execution
            """;

    private static final String OUTBOX = """
            SELECT
                COUNT(*) FILTER (WHERE status IN ('PENDING', 'IN_FLIGHT')) AS pending,
                COUNT(*) FILTER (WHERE status = 'DEAD_LETTERED') AS dead_lettered,
                COALESCE(
                    EXTRACT(EPOCH FROM (
                        CURRENT_TIMESTAMP - MIN(created_at)
                            FILTER (WHERE status IN ('PENDING', 'IN_FLIGHT'))
                    )),
                    0
                ) AS oldest_pending_age
            FROM workflow_outbox
            """;

    private final JdbcTemplate jdbcTemplate;
    private final AtomicLong pendingExecutions = new AtomicLong();
    private final AtomicLong deadLetteredExecutions = new AtomicLong();
    private final AtomicReference<Double> oldestPendingExecutionAge = new AtomicReference<>(0.0);
    private final AtomicLong pendingOutboxEvents = new AtomicLong();
    private final AtomicLong deadLetteredOutboxEvents = new AtomicLong();
    private final AtomicReference<Double> oldestPendingOutboxAge = new AtomicReference<>(0.0);

    public WorkflowBacklogMetrics(JdbcTemplate jdbcTemplate, MeterRegistry meterRegistry) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
        Objects.requireNonNull(meterRegistry, "meterRegistry must not be null");
        registerGauge(meterRegistry, "pending_executions", pendingExecutions);
        registerGauge(meterRegistry, "dead_lettered_executions", deadLetteredExecutions);
        registerGauge(
                meterRegistry,
                "oldest_pending_execution_age_seconds",
                oldestPendingExecutionAge);
        registerGauge(meterRegistry, "pending_outbox_events", pendingOutboxEvents);
        registerGauge(meterRegistry, "dead_lettered_outbox_events", deadLetteredOutboxEvents);
        registerGauge(meterRegistry, "oldest_pending_outbox_age_seconds", oldestPendingOutboxAge);
    }

    @Scheduled(
            fixedDelayString = "${pricing.workflow.telemetry.backlog-refresh-ms:30000}",
            initialDelayString = "${pricing.workflow.telemetry.backlog-initial-delay-ms:0}")
    public void refresh() {
        update(EXECUTIONS, pendingExecutions, deadLetteredExecutions, oldestPendingExecutionAge);
        update(OUTBOX, pendingOutboxEvents, deadLetteredOutboxEvents, oldestPendingOutboxAge);
    }

    private void update(
            String query,
            AtomicLong pending,
            AtomicLong deadLettered,
            AtomicReference<Double> oldestPendingAge) {
        Map<String, Object> values = jdbcTemplate.queryForMap(query);
        pending.set(number(values, "pending").longValue());
        deadLettered.set(number(values, "dead_lettered").longValue());
        oldestPendingAge.set(number(values, "oldest_pending_age").doubleValue());
    }

    private static Number number(Map<String, Object> values, String name) {
        Object value = values.get(name);
        if (!(value instanceof Number number)) {
            throw new IllegalStateException("Workflow backlog query returned an invalid value.");
        }
        return number;
    }

    private static void registerGauge(MeterRegistry registry, String name, AtomicLong value) {
        registry.gauge(
                "pricing.workflow.backlog." + name,
                Tags.empty(),
                value,
                AtomicLong::doubleValue);
    }

    private static void registerGauge(
            MeterRegistry registry,
            String name,
            AtomicReference<Double> value) {
        registry.gauge(
                "pricing.workflow.backlog." + name,
                Tags.empty(),
                value,
                current -> current.get());
    }
}
