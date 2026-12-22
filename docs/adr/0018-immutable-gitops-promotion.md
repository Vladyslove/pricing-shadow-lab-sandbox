# ADR 0018: Promote Immutable Images Through GitOps

- Status: Proposed — environment promotion is specified by manifest tests

## Context

The AWS foundation can publish container images, but deploying a mutable tag
directly makes rollback and environment comparison ambiguous. Database
credentials must not be copied into Git or image configuration.

## Decision

Publish images to ECR using the Git commit SHA as an immutable tag. Use
separate Kustomize overlays and Argo CD applications for development and
staging. Development may auto-sync; staging requires an explicit promotion.
Resolve database credentials from AWS Secrets Manager through External Secrets
Operator.

## Consequences

- An image promotion is a reviewable Git change that can be reverted.
- Argo CD reconciliation and pod readiness provide deployment/rollback signals.
- External Secrets Operator and AWS identity must be configured in the cluster
  before the environment overlays can be applied.
- Manifests are validated locally; no cluster deployment is implied.
