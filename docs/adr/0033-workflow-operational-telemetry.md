# ADR 0033: Instrument Workflow Operations Without Setting Premature SLOs

- Status: Accepted for the non-production lab

## Context

Phase 52 added an optional SQS adapter for independent workflow jobs. It is
disabled by default, and no live queue, representative workload, or workflow
latency baseline exists. The operations phase needs bounded signals and local
failure exercises without implying that metrics are already exported to a
hosted backend or that production SLOs have been established.

## Decision

- Measure delivery outcomes, accepted-to-first-attempt age, processing and
  outbox-publish duration, and PostgreSQL execution/outbox backlog.
- Use finite outcome labels only. Never attach tenant IDs, execution IDs,
  event IDs, URLs, payload values, or exception messages to metric labels.
- Add OpenTelemetry observations around SQS delivery and outbox publication.
  Retain the existing 10% sampling default and keep OTLP exporters disabled
  until valid endpoints and secret references are configured.
- Export a datasource-selectable Grafana dashboard and an operations runbook.
  Treat the panels as SLIs, not alert rules.
- Defer numeric workflow SLOs until a repeatable local load exercise measures
  the workload distribution and resource limits.
- Use LocalStack and PostgreSQL Testcontainers for failure exercises. Do not
  provision AWS, a Grafana stack, Kubernetes resources, or deployment changes.

## Consequences

- Timer buckets are fixed measurement bins; they are not latency guarantees or
  SLO thresholds.
- Queue age is measured from durable acceptance to the first worker attempt. It
  includes outbox and transport delay and is not the SQS
  `ApproximateAgeOfOldestMessage`.
- Backlog gauges report PostgreSQL workflow/outbox state, not SQS source-queue
  depth or AWS DLQ size. CloudWatch is required for those AWS-native signals.
- Backlog aggregates run every 30 seconds by default only while SQS is enabled.
  Their query cost must be measured before applying them to a large,
  unbounded history.
- Counters and timers are process-local and reset on restart. A configured
  Prometheus scraper or OTLP backend is required for historical analysis.
- The dashboard is importable but no live datasource, trace backend, numeric
  alert threshold, or production runbook is created.

## Evidence

- `src/main/java/com/lab/pricing/workflow/WorkflowTelemetry.java`
- `src/main/java/com/lab/pricing/workflow/WorkflowBacklogMetrics.java`
- `observability/grafana/workflow-operations-dashboard.json`
- `docs/runbooks/workflow-operations.md`
- `src/test/java/com/lab/pricing/workflow/WorkflowSqsDeliveryIntegrationTest.java`
