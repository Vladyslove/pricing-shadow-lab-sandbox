# Phase 39 — Promote Grafana Metrics Images

## Promotion

The API and engine images for commit `2d73abc4462e47abc83103bc4344507ffb5f5fc0`
were published to the existing ECR repository. Dev and stage now pin each
service independently to its matching immutable tag:

- API: `sha-2d73abc4462e47abc83103bc4344507ffb5f5fc0`
- Engine: `engine-sha-2d73abc4462e47abc83103bc4344507ffb5f5fc0`

Dev auto-syncs. Stage stays manual and is promoted only after dev is healthy.
Rollback by reverting the relevant service tag in that environment's leaf
overlay and syncing only its Argo CD Application.

Metrics exporters remain disabled until the Grafana Cloud stack endpoint and
namespace authorization Secrets are provisioned. This promotion does not send
telemetry to Grafana Cloud.
