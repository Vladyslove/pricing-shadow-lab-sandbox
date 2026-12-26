# Architecture Decision Records

ADRs record why an architectural decision was made, its trade-offs, and
whether it still applies. Each curated commit adds or updates the ADR for its
roadmap milestone. These records do not imply production deployment.

- [ADR 0001: Keep the learning lab self-contained](0001-project-foundation.md)
- [ADR 0002: Model money and rounding explicitly](0002-money-and-rounding.md)
- [ADR 0003: Preserve and replace pricing behavior deliberately](0003-pricing-rules.md)
- [ADR 0004: Compare shadow results without changing the served price](0004-shadow-comparison.md)
- [ADR 0005: Persist calculation history separately from entity revisions](0005-persistence-and-audit.md)
- [ADR 0006: Keep REST and GraphQL contracts distinct](0006-rest-and-graphql.md)
- [ADR 0007: Version Kafka events with Avro](0007-kafka-avro.md)
- [ADR 0008: Reconcile pricing as an offline batch](0008-batch-reconciliation.md)
- [ADR 0009: Make CI the quality-gate entry point](0009-gitlab-ci.md)
- [ADR 0010: Generate OpenAPI from the REST implementation](0010-openapi.md)
- [ADR 0011: Keep a modular monolith with a pure pricing core](0011-modular-monolith.md)
- [ADR 0012: Read shared runtime routing configuration from PostgreSQL](0012-postgresql-runtime-routing.md)
- [ADR 0013: Use Micrometer observations and OTLP](0013-micrometer-otlp-observability.md)
- [ADR 0014: Keep cloud delivery declarative and cost bounded](0014-cloud-delivery.md)
- [ADR 0015: Keep the framework baseline on patched dependencies](0015-patched-framework-baseline.md)
- [ADR 0016: Version environment routing flags and restart semantics](0016-version-environment-routing-flags.md)
- [ADR 0017: Keep the AWS foundation private and opt-in](0017-private-aws-foundation.md)
- [ADR 0018: Promote immutable images through GitOps](0018-immutable-gitops-promotion.md)
- [ADR 0019: Send OTLP telemetry to Datadog with external credentials](0019-external-datadog-otlp.md)
- [ADR 0020: Review Terraform plans and gate GitHub Actions applies](0020-github-actions-terraform-delivery.md)
- [ADR 0021: Keep reliable workflow rules in a transport-neutral core](0021-transport-neutral-workflow-core.md)
- [ADR 0022: Keep observability instrumentation vendor-neutral](0022-vendor-neutral-observability.md)
- [ADR 0023: Extract a stateless pricing engine service](0023-pricing-engine-service.md)
- [ADR 0024: Keep Spring Boot after the local Quarkus benchmark](0024-keep-spring-after-quarkus-engine-benchmark.md)
- [ADR 0025: Keep Kubernetes PostgreSQL for the current lab](0025-keep-postgresql-for-current-lab.md)
- [ADR 0026: Keep EKS for the current service runtime](0026-keep-eks-for-current-service-runtime.md)
- [ADR 0027: Publish applied price updates through a transactional outbox](0027-transactional-price-update-outbox.md)
- [ADR 0029: Retire the Datadog-specific lab integration](0029-retire-datadog-specific-lab-integration.md)
