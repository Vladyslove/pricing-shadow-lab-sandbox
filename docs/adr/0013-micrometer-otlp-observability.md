# ADR 0013: Use Micrometer Observations and OTLP

- Status: Accepted
- Date: 2026-12-20

## Context

The application has synchronous APIs, database operations, Kafka, and batch
work. Diagnosing behavior requires correlated logs, metrics, and traces, while
local development must not require a paid observability account.

## Decision

Use Spring Boot Actuator and Micrometer Observation for application-level
signals, with optional OTLP tracing export and Prometheus metrics inspection.
Expose health, metrics, and Prometheus Actuator endpoints. Configure OTLP
traces, metrics endpoints, and sampling through environment-backed settings;
keep remote export disabled by default. Add bounded routing tags only; never
use order IDs, customer identifiers, or other high-cardinality values as
metric labels.

## Consequences

- Local metrics and traces can be inspected without Datadog credentials.
- Datadog Agent configuration is optional and receives its API key from an
  external secret source.
- A live SaaS integration is a separate deployment exercise, not assumed by
  unit or integration tests.
- Grafana Cloud may receive metrics through direct OTLP export in the
  non-production lab. Keep metrics export disabled until its endpoint and
  authorization Secret are configured.
- Grafana authorization tokens remain outside source control and are supplied
  through a namespace Secret.
- Datadog credentials remain outside source control and are supplied only to
  the optional local Agent/remote integration.
- The Datadog-specific Agent and credential wiring was later retired; see
  ADR 0029. Micrometer, Prometheus, and OpenTelemetry instrumentation remain.
