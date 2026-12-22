# ADR 0014: Keep Cloud Delivery Declarative and Cost Bounded

- Status: Proposed — delivery constraints are defined by tests
- Date: 2026-12-20

## Context

The lab needs repeatable deployment examples without embedding secrets or
creating paid resources automatically.

## Decision

Use a non-root Java runtime image and Kustomize for the local
container/Kubernetes path. Argo CD reconciles the selected overlay from Git.
Terraform describes a private, encrypted, cost-bounded Aurora example; CI
validates it but never applies it. Secrets are created or sourced externally.
The sample PostgreSQL `emptyDir` is disposable.

## Consequences

- Local manifests can be rendered without a running cluster.
- A real deployment requires a configured cluster, repository credentials,
  secret management, persistent database storage, and cost review.
- Environment promotion and cloud deployment remain follow-up work until
  validated against a live environment.
- Tests check non-root execution, resource/health settings, secret references,
  local overlay/Argo CD wiring, and Terraform cost and network constraints.
