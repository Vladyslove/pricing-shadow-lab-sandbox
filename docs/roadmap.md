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

9. **CI and quality gates** — GitHub Actions verification and immutable image
   publishing. ADRs 0009 and 0031.
10. **OpenAPI** — generated REST description with a contract test. ADR 0010.
11. **Modular pricing core** — preserve a pure Java module and enforce
    dependency direction. ADR 0011.
12. **Runtime pricing flags** — shared bucket configuration and kill switch.
    ADR 0012.

## D — Observability and Cloud Delivery

13. **Observability** — bounded-cardinality metrics, Micrometer observations,
    vendor-neutral OTLP traces, and Prometheus metrics. ADR 0013.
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
4. **Hosted metrics exercise** — Grafana Cloud Free was selected for metrics-only
    OTLP export in Phase 38. Datadog-specific wiring was retired by ADR 0029.

## F — Infrastructure Delivery Controls

1. **GitHub Actions Terraform workflow** — validate on pull requests, show a
   saved resource plan from `main`, and gate application behind a reviewed
   GitHub Environment. Bootstrap OIDC and remote state with a one-time,
   operator-approved Terraform apply. ADR 0020.

## G — Domain-Neutral Reliability Workflows

The pricing migration scenario remains one vertical example. Its calculation
engine is a separate stateless service; persistence and workflow orchestration
remain in the API service. This is a learning architecture, not evidence of a
production system or client.

1. **Workflow lifecycle core** — tenant-scoped idempotency identity, explicit
   execution transitions, bounded attempts, jittered backoff, and terminal
   dead-letter state. Persistence and transport are deliberately separate.
   ADR 0021.
2. **Durable workflow API and storage** — atomically persist execution state
   and an outbox record; add tenant-scoped uniqueness, payload fingerprints,
   concurrency control, and failure-window tests.

   **Phase 50 result:** Added an internal `ClusterIP`-only intake API with a
   versioned JSON envelope, canonical payload fingerprints, tenant-scoped
   idempotency, status lookup, and a transactional `WORKFLOW_ACCEPTED` outbox.
   Duplicate same-payload submissions return the existing execution; changed
   content under the same tenant/key conflicts. No worker, publisher,
   authentication, transport adapter, or deployment change is included.
   The caller-supplied tenant ID is not an authenticated identity. See ADR 0030.

3. **Transport adapters** — compare SQS for independent work delivery with
   Kafka for retained/replayable event streams; add DLQ and idempotent consumer
   behavior.

   **Phase 52 result:** Selected SQS Standard for independent workflow jobs;
   Kafka remains the price-update event stream. The optional SQS adapter
   publishes the workflow outbox at least once, runs the
   `PRICE_RECALCULATION` handler, and records completion plus an inbox event ID
   atomically with the price result. Duplicate delivery does not persist the
   calculation twice. Handler failures use bounded retries/visibility and
   SQS redrive; the worker marks terminal executions dead-lettered while the
   SQS DLQ retains the message. An internal service can replay publisher
   failures held in the PostgreSQL outbox. Tests use LocalStack and PostgreSQL
   Testcontainers; no AWS resources or deployment were changed. See ADR 0032.

4. **Operations and telemetry** — queue-age and workflow SLOs, bounded metrics,
   sampled traces, dashboards, runbooks, and cost-aware failure exercises.

   **Phase 53 result:** Added bounded delivery counters, first-attempt queue-age
   and processing/publisher timers, and PostgreSQL backlog gauges while SQS is
   enabled. Added sampled OpenTelemetry observations, an importable Grafana
   dashboard, a local-only failure runbook, and ADR 0033. Numeric SLO targets
   remain deferred until a repeatable local workload baseline exists. No
   exporter, hosted stack, AWS resource, or deployment was enabled.
5. **AWS/GitOps deployment** — add only the VPC/worker/networking needed for
   the chosen exercise, keep Plan visible and Apply approval-gated, and
   time-box disposable EKS/Argo CD resources.

   **Phase 56 result (code only):** Added opt-in SQS Standard/DLQ Terraform,
   an app-scoped EKS Pod Identity role for the existing API Deployment,
   disabled-by-default dev/stage configuration, and a separate queue-destroy
   confirmation. The existing EKS cluster and queue were inspected read-only.
   No Terraform plan/apply, image push, or Argo sync was performed. See ADR 0036.
6. **Tooling-neutral observability** — retain OpenTelemetry/Prometheus
   instrumentation, use Grafana Cloud for application metrics, and CloudWatch
   for AWS infrastructure signals. ADR 0022.

   **Phase 58 result (local-only):** Added a disposable Podman Compose stack
   with PostgreSQL, API, pricing engine, Prometheus, and a provisioned Grafana
   application dashboard. All host ports bind to loopback; app OTLP export,
   tracing, and SQS remain disabled. The engine now exposes its own
   `/actuator/prometheus` endpoint. No cloud resources or deployments changed.
   See the [local observability runbook](runbooks/local-observability.md).

## H — Architecture Investigations

These investigations are questions, not approved migrations. Rank them by
measurable value, cost, and operational fit before adding another runtime,
database, broker, or service. See
[`architecture-investigation-roadmap.md`](architecture-investigation-roadmap.md)
for the current-state inventory, decision criteria, and recommended order.

Phase 43 completed the local Quarkus versus Spring Boot engine comparison.
Spring Boot remains the deployed baseline; the Quarkus module is an isolated
benchmark variant. See
[ADR 0024](adr/0024-keep-spring-after-quarkus-engine-benchmark.md). ADR 0025
records the accepted decision to keep Kubernetes PostgreSQL for the current
lab and defer Aurora provisioning. Phase 45's read-only compute study proposes
retaining EKS for the current learning runtime; the user accepted
[ADR 0026](adr/0026-keep-eks-for-current-service-runtime.md). No
infrastructure was provisioned. A minimal local Kafka/outbox exercise remains
a later investigation.
