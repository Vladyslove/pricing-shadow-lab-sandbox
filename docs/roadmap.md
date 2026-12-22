# Roadmap and Curated Commit Stages

This repository starts from a sanitized snapshot of an existing private
learning project. Its public commit sequence is curated to show functional
milestones, not copied from the private repository's history. Commit timestamps
show when this public history was assembled, not when the features were first
written.

Each milestone has a matching Architecture Decision Record (ADR). The ADRs
capture design choices and trade-offs; they do not imply production use.
For behavior changes, a milestone may appear as a tests commit followed by an
implementation commit; both commits add or update that milestone's ADR.

## A — Pricing Core and Shadow Behavior

1. **Foundation and project boundary** — standalone learning project, build
   conventions, and explicit non-production scope. ADR 0001.
2. **Money and rounding contract** — currency-aware values and rounding
   boundaries. ADR 0002.
3. **Pricing rules** — legacy behavior, new calculation, tax, FX, and
   characterization coverage. ADR 0003.
4. **Shadow comparison and routing** — diff categories, canary selection,
   async comparison, and batch summaries. ADR 0004.

## B — Persistence and Service Integrations

5. **Persistence and audit** — PostgreSQL, Flyway, Envers, and immutable
   calculation snapshots. ADR 0005.
6. **REST and GraphQL APIs** — API mapping and separate API contracts.
   ADR 0006.
7. **Kafka and Avro** — event serialization and version-guarded upserts.
   ADR 0007.
8. **Mapping and reconciliation batch** — MapStruct and offline Spring Batch
   processing. ADR 0008.

## C — Quality, Contracts, and Runtime Control

9. **CI and quality gates** — GitLab pipeline for Java verification and
   container packaging. ADR 0009.
10. **OpenAPI** — generated REST description with a contract test. ADR 0010.
11. **Modular pricing core** — preserve a pure Java module and enforce
    dependency direction. ADR 0011.
12. **Runtime pricing flags** — shared bucket configuration and kill switch.
    ADR 0012.

## D — Observability and Cloud Delivery

13. **Observability** — bounded-cardinality metrics, Micrometer observations,
    OTLP traces, and optional Datadog export. ADR 0013.
14. **Container and cloud delivery** — Docker, Kustomize, Argo CD, and
    cost-bounded Aurora/Terraform examples. ADR 0014.

Local builds remain the fast feedback path. Cloud provisioning is not run by
CI and requires a separate cost review and teardown plan.

## E — Production-Like Cloud Follow-Up

The earlier learning snapshot listed these follow-ups. They are intentionally
separate milestones; files will be introduced with their tests and ADRs rather
than copied wholesale.

1. **Environment-specific routing flags** — version-controlled `dev` and
    `stage` profiles, canary values, and tested restart/rollout semantics.
    ADR 0016.
2. **AWS foundation** — existing private networking, ECR/EKS, Aurora,
    short-lived GitHub OIDC credentials, and cost/teardown checks. Never apply
    cloud resources automatically in CI. EKS is opt-in. ADR 0017.
3. **Immutable GitOps delivery** — build/publish images with GitHub Actions,
    promote immutable tags through Argo CD overlays, use external secret
    management, and verify rollout/rollback. ADR 0018.
4. **Live Datadog integration** — connect a real Datadog site using external
    secrets and verify correlated logs, metrics, and traces. ADR 0019.

## F — Infrastructure Delivery Controls

1. **GitHub Actions Terraform workflow** — validate on pull requests, show a
   saved resource plan from `main`, and gate application behind a reviewed
   GitHub Environment. Bootstrap OIDC and remote state with a one-time,
   operator-approved Terraform apply. ADR 0020.
