# Phase 38 — Grafana Cloud Metrics

## Design

The persistence/API service and pricing engine can send Micrometer metrics
directly to the Grafana Cloud OTLP endpoint. This non-production setup adds no
collector or dashboard workload to EKS. Metrics use a 60-second export step and
bounded `application`, `environment`, and existing `bucket` tags. Order IDs,
customer data, traces, and logs are not exported by this exercise.

The exporters stay disabled by default. Dev and stage must not enable them until
the Grafana stack endpoint and authorization Secret exist. Tracing sampling is
set to zero in those environments to prevent the previous attempts to export
sampled spans to an unavailable local OTLP endpoint.
The hosted free tier has usage limits, and AWS network egress/NAT processing may
still incur usage-based charges.

## Grafana Cloud setup

In the Grafana Cloud Portal, open the chosen stack's **Configure > OpenTelemetry**
connection instructions and retrieve its endpoint and authorization header.
Use the metrics-specific URL exactly as supplied; for OTLP/HTTP it includes
`/otlp/v1/metrics`. The endpoint is configuration, not a credential.

Create a Kubernetes Secret named `grafana-cloud-otlp` in each target namespace.
Its `authorization` key holds only the `Basic ...` header value. Deployments
read it through the optional `GRAFANA_CLOUD_OTLP_AUTHORIZATION` environment
variable. Never add the token or encoded header to Git, a ConfigMap, or chat.
Provision the Secret through a secure local workflow; the External Secrets
Operator is not installed in this cluster.

After the Secret exists, set `OTEL_EXPORTER_OTLP_METRICS_ENDPOINT` and change
`OTEL_METRICS_ENABLED` to `true` in both the API and engine ConfigMaps for the
selected environment. Dev auto-syncs; stage still requires an explicit sync.
Because deployments consume these values through `envFrom`, restart the
corresponding API and engine Deployments after the ConfigMap change. Do not
enable tracing or log export as part of this metrics-only phase.

## Current status

The code and deployment manifests are wired for Grafana Cloud, but no stack
endpoint or authorization token has been provisioned. Export remains disabled,
so no data has been sent and no Grafana Cloud dashboard can show this lab yet.
Once provisioned, validate ingestion in Grafana Cloud Explore before adding
saved dashboards or expanding telemetry.
