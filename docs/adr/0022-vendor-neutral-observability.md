# ADR 0022: Keep Observability Instrumentation Vendor-Neutral

- Status: Accepted for the non-production lab

## Context

The lab needs a visible way to inspect application behavior, but per-host
commercial monitoring plans can dominate the recurring cost of a small personal
environment. Instrumentation should remain useful if the hosted backend changes.

## Decision

Use Micrometer/Prometheus and OpenTelemetry as the application instrumentation
interfaces. Keep Datadog export optional and exporters disabled by default.
Start hosted dashboard and telemetry exercises with a free tier, bounded
sampling, short retention, and explicit usage checks. Treat CloudWatch as an
AWS-native infrastructure signal source, not a reason to couple application
telemetry to AWS.

## Consequences

- Grafana Cloud Free is the default hosted application-telemetry experiment;
  New Relic Free is an alternative, and Datadog is an optional comparison.
- Backend selection is a deployment configuration, not a domain-code change.
- Free tiers have quotas, feature restrictions, and retention limits; monitor
  usage and do not assume the account's AWS credits pay for external SaaS.
- Do not add high-cardinality tenant, execution, request, URL, or error-text
  attributes to metric labels.
- No live observability vendor account is required for local development.
- The optional Datadog-specific integration was later retired by ADR 0029.
