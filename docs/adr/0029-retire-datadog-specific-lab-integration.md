# ADR 0029: Retire the Datadog-Specific Lab Integration

- Status: Accepted

## Context

The repository once included an optional local Datadog Agent and direct
`DD_API_KEY` headers for OTLP traces and metrics. No application dependency,
Kubernetes workload, Terraform resource, or CI integration used Datadog. The
Agent and remote exporters were opt-in and disabled by default.

Phase 38 selected Grafana Cloud Free for a metrics-only hosted exercise. Its
endpoint and authorization Secret have not been provisioned, so metrics export
remains disabled. The application already exposes vendor-neutral Micrometer,
Prometheus, and OpenTelemetry signals for local inspection and future backends.

## Decision

- Remove the Datadog Agent Compose service, its OpenMetrics scrape config, and
  Datadog-specific OTLP credential headers.
- Keep Micrometer, Prometheus, and generic OTLP endpoint/toggle configuration.
  Keep Grafana Cloud metrics authorization separate and disabled until its
  endpoint and Secret are configured.
- Do not provision a Datadog account, Agent, or exporter as part of this lab.
- Retain ADRs 0013, 0019, and 0022 and the verification history; mark ADR 0019
  superseded for the active lab configuration.

## Consequences

- Local application metrics no longer require a vendor Agent or API key.
- The repository has no Datadog-specific runtime, credential, or deployment
  configuration. The negative OTLP configuration test guards against
  reintroducing provider-specific headers.
- Existing Grafana Cloud integration remains opt-in and has no live exporter
  until endpoint and authorization are provisioned.
- Reconsider Datadog only after a concrete observability requirement and a
  separate cost/usage decision.

## Evidence

- `compose.datadog.yml` and
  `config/datadog/conf.d/openmetrics.d/conf.yaml` were the only Agent assets.
- `src/main/resources/application.yml` held the two `DD_API_KEY` header mappings.
- No Datadog dependency or Kubernetes/Terraform/CI integration was found.
- Phase 38's local record selected Grafana Cloud Free metrics-only; its endpoint
  and authorization Secret remain unconfigured.
