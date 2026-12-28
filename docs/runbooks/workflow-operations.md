# Workflow Operations Runbook

## Scope and current limits

This runbook covers the optional, internal SQS workflow adapter. It does not
authorize production use, public exposure, AWS provisioning, or deployment.
SQS and OTLP export remain disabled by default.

The Grafana dashboard is
[`observability/grafana/workflow-operations-dashboard.json`](../../observability/grafana/workflow-operations-dashboard.json).
Import it into Grafana and select a Prometheus-compatible data source. No live
Grafana stack, data source, queue, or alert rule is provisioned by this
repository change.

The dashboard reports service-level indicators, not numeric objectives. The
lab has no representative workflow load baseline. Define alert thresholds and
numeric SLOs only after the local load exercise records latency distributions,
failure rates, and resource limits.

## Signals

The API's `/actuator/prometheus` endpoint exposes these workflow measurements
when `PRICING_WORKFLOW_SQS_ENABLED=true`:

| Metric | Meaning |
| --- | --- |
| `pricing_workflow_deliveries_total{outcome}` | Bounded delivery outcomes such as `started`, `succeeded`, `failed`, `deferred`, `busy`, `duplicate`, and `dead_lettered`. |
| `pricing_workflow_queue_age_seconds` | Age from database acceptance to the first worker attempt. This includes outbox and transport delay; it is not the SQS `ApproximateAgeOfOldestMessage`. |
| `pricing_workflow_processing_duration_seconds{outcome}` | Handler and transactional completion duration, separated into success and failure. |
| `pricing_workflow_outbox_publish_seconds{outcome}` | Outbox send and published-state update duration. |
| `pricing_workflow_backlog_pending_executions` | Database executions in `ACCEPTED` or `RETRY_WAIT`. |
| `pricing_workflow_backlog_oldest_pending_execution_age_seconds` | Age of the oldest pending execution in PostgreSQL. |
| `pricing_workflow_backlog_dead_lettered_executions` | Terminal executions recorded as dead-lettered in PostgreSQL. |
| `pricing_workflow_backlog_pending_outbox_events` | Database outbox rows awaiting or in-flight for publication. |
| `pricing_workflow_backlog_dead_lettered_outbox_events` | Publisher failures recorded in the PostgreSQL outbox. |

Database gauges refresh every 30 seconds by default. Change
`PRICING_WORKFLOW_BACKLOG_REFRESH_MS` only after considering query frequency and
database load. The aggregate query is intended for this low-volume lab; measure
it before using it with a large, unbounded workflow history.

Metrics have no tenant, execution, event, URL, payload, or exception-message
labels. Outcome labels are finite enums. Timer bucket boundaries are fixed
measurement bins, not SLO targets. Counters and timers are process-local and
reset on restart; use an external metrics store for historical rates.

The worker and publisher create OpenTelemetry observations for their operations.
The configured trace sampling probability defaults to 10%; trace export remains
off unless `OTEL_TRACING_ENABLED=true` and a valid collector endpoint is
configured. Metric OTLP export remains off unless `OTEL_METRICS_ENABLED=true`
and a valid endpoint and secret reference exist. Do not put credentials in
tracked files, dashboard JSON, or command output. No log exporter is enabled
here.

The backlog gauges describe PostgreSQL state, not the live SQS queue depth or
AWS DLQ. Obtain SQS queue-depth and DLQ metrics from CloudWatch only after an
AWS queue is intentionally provisioned. The database outbox dead-letter state
and SQS DLQ are separate recovery surfaces.

## Triage

1. Check `/actuator/health` and `/actuator/prometheus` from the internal
   service network. A Prometheus endpoint is not a historical store; confirm a
   scraper and data source before expecting dashboard history.
2. If pending execution age rises, compare pending executions, pending outbox
   events, publish duration, and delivery outcomes. Rising outbox backlog
   points to publisher/database/transport delivery; a published outbox with
   rising execution age points to worker processing or queue availability.
3. If the PostgreSQL execution dead-letter gauge rises, inspect the sanitized
   `last_failure_code` through the existing tenant-scoped workflow status path.
   Do not use tenant or execution IDs as metric labels.
4. If the outbox dead-letter gauge rises, the internal replay operation only
   requeues database outbox rows. It does not redrive messages already in the
   SQS DLQ. No operator-facing SQS DLQ replay API is included in this phase.
5. Before changing retry, visibility, or polling settings, verify the source
   queue redrive policy, DLQ retention, IAM scope, and expected request volume.
   This phase does not create or inspect a live AWS queue.

## Cost-aware local failure exercise

Use the existing LocalStack SQS and PostgreSQL Testcontainers integration test
to exercise successful delivery, duplicate suppression, handler retries,
terminal dead-lettering, and database outbox replay without AWS requests:

```powershell
$env:DOCKER_HOST = 'npipe:////./pipe/docker_engine'
.\gradlew.bat --no-daemon :test `
  --tests com.lab.pricing.workflow.WorkflowSqsDeliveryIntegrationTest `
  --rerun-tasks --console=plain
Remove-Item Env:\DOCKER_HOST -ErrorAction SilentlyContinue
```

The test uses disposable local containers only. Do not point it at a live SQS
endpoint or production database. AWS cost, queue-depth history, and end-to-end
cloud trace delivery are not measured by this exercise.
