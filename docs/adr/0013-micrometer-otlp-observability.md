# ADR 0013: Use Micrometer Observations and OTLP

- Status: Proposed — trace export and bounded metric dimensions are specified by tests
- Date: 2026-12-20

## Context

The application has synchronous APIs, database operations, Kafka, and batch
work. Diagnosing behavior requires correlated logs, metrics, and traces, while
local development must not require a paid observability account.

## Decision

Use Spring Boot Actuator and Micrometer Observation for application-level
signals, with optional OTLP tracing export and Prometheus metrics inspection.
Configure the OTLP endpoint and sampling through environment-backed settings.
Add bounded routing tags only; never use order IDs, customer identifiers, or
other high-cardinality values as metric labels.

## Consequences

- Local metrics and traces can be inspected without Datadog credentials.
- Datadog Agent configuration is optional and receives its API key from an
  external secret source.
- A live SaaS integration is a separate deployment exercise, not assumed by
  unit or integration tests.
- The tests-first commit verifies OTLP tracing auto-configuration and bounded
  route metric labels.
