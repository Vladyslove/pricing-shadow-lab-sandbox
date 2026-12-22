# ADR 0019: Send OTLP Telemetry to Datadog With External Credentials

- Status: Proposed — credential and endpoint mapping is specified by tests

## Context

The application can export OTLP, and the optional local Agent can receive it.
The cloud follow-up needs a real Datadog site, but credentials must remain
outside the repository and tests must not require a paid account.

## Decision

Use environment variables for Datadog's regional OTLP trace and metrics
endpoints and the `DD_API_KEY` header. Keep both exporters disabled by default.
Tests use a clearly fake key and inspect configuration only; they do not
contact Datadog.

## Consequences

- Operators supply `DD_API_KEY`, `OTEL_EXPORTER_OTLP_TRACES_ENDPOINT`, and
  `OTEL_EXPORTER_OTLP_METRICS_ENDPOINT` through a secret manager or local
  environment.
- Enabling export is an explicit deployment decision; local tests remain offline.
- Live telemetry, log correlation, and retention still require a configured
  account and cluster integration exercise.
