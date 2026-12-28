# Architecture Overview

## Runtime Shape

The pricing runtime has two Spring Boot deployables and separate Java modules:

- `pricing-engine-service`: stateless internal REST/JSON API for pricing and
  shadow comparison.
- `pricing-core`: framework-independent pricing calculations, FX support, and
  shadow comparison, included in the engine runtime only.
- `pricing-contracts`: immutable request, result, and model records shared
  across the service boundary.
- `workflow-core`: migration routing policy and tenant-scoped asynchronous
  execution rules.
- Root Spring Boot service: REST/OpenAPI, GraphQL, PostgreSQL persistence,
  durable workflow intake/outbox, Kafka/Avro, batch reconciliation, and routing
  orchestration.

`pricing-engine-quarkus` is an experimental local benchmark module for the
stateless engine only. It is not published or deployed; the running API and
engine remain the Spring Boot services. The local comparison and decision are
recorded in [ADR 0024](adr/0024-keep-spring-after-quarkus-engine-benchmark.md).

The persistence service calls the engine and stores its calculation and audit
snapshot. Batch reconciliation sends stored breakdowns to the engine for diff
classification. The persistence service depends on `pricing-contracts` and
`workflow-core`, not on `pricing-core`. Durable workflow submission, atomic
outbox storage, and the optional SQS worker live in the persistence service.
Kafka remains the price-update event stream. ArchUnit protects the pricing
package boundaries.

The workflow intake API uses explicit tenant IDs for internal lab idempotency
and status scoping. It does not authenticate callers; the API remains behind
the Kubernetes `ClusterIP` Service. Public exposure requires tenant identity
from a verified authentication principal.

The workflow SQS adapter is disabled by default. It leases outbox rows, sends
versioned JSON events at least once, and uses an inbox event-ID key to make
handler persistence idempotent. `PRICE_RECALCULATION` is the first handler.
Handler failures use SQS visibility and the queue's redrive policy; provision a
Standard queue and DLQ with `maxReceiveCount=5` before enabling a non-local
environment. No queue or IAM resource is provisioned by this repository phase.

## Price Calculation Path

1. `POST /api/price-calculations` receives an immutable `OrderContext`.
2. The persistence service asks its database-backed router to apply bucket
   mode, canary percentage, and the global kill switch.
3. A new route calls `POST /internal/v1/prices`; a legacy route calls
   `/internal/v1/legacy-prices`.
4. Shadow mode calls `/internal/v1/shadow-comparisons`, serves the legacy
   result, and returns the diff alongside the route decision.
5. The persistence service stores the selected result and audit snapshot.
6. Batch reconciliation calls `POST /internal/v1/shadow-diffs` to classify
   stored legacy/new breakdowns.

The lab models these behaviors for testing and learning. It does not process
real orders or customer payments.

## Contracts and Persistence

- REST contract: Springdoc-generated OpenAPI at `/v3/api-docs`.
- Internal pricing contract: `pricing-contracts` records over REST/JSON.
- GraphQL contract: `src/main/resources/schema/pricing.graphqls`.
- Kafka event contract: `src/main/resources/avro/price-update-event.avsc`.
- Database schema: Flyway migrations under `src/main/resources/db/migration`.
- Dev and stage currently run PostgreSQL 16 in Kubernetes with one 5 GiB gp3
  volume per environment. Aurora is an unapplied Terraform option, not the
  current database.
- Price calculation revisions: Hibernate Envers.
- Immutable calculation inputs and outcomes: audit snapshot tables.

## Runtime Routing Configuration

The persistence service reads bucket mode/canary percentage and the global
kill switch from PostgreSQL for each routing decision in a repeatable-read
transaction. Routing stays in the orchestration service; the pricing engine
does not own feature flags or database state.

The local, dev, and stage aggregate Kustomize overlays render both services.
Argo CD instead reconciles separate API and engine paths in each environment.
The API Application owns PostgreSQL and its namespace; the engine Application
owns only the stateless pricing engine. Both use immutable image references,
so either service can be synced or rolled back independently. Dev and local
auto-sync; stage remains manual-sync after dev health is verified.

The services still share one Git repository and the `pricing-contracts` module.
Keep their REST contract backward-compatible when promoting one image without
the other.

## Observability and Delivery

The application exposes health, metrics, and Prometheus endpoints through
Actuator. Routing creates a Micrometer Observation with a bounded `bucket` tag;
order identifiers are not metric labels. OTLP tracing is configurable, and
Grafana Cloud OTLP metrics export is optional. Remote metrics export is disabled
until its endpoint and authorization Secret are configured. Workflow telemetry
should use bounded status/operation labels;
tenant IDs, idempotency keys, execution IDs, URLs, and free-form failure text
must not become metric dimensions.

GitHub Actions runs Gradle verification on pull requests and publishes the
persistence and engine images to the same ECR repository with distinct
immutable tag prefixes. Terraform remains an optional learning asset.

See [`platform-evolution.md`](platform-evolution.md) for the domain-neutral
workflow direction, telemetry comparison, and staged cloud roadmap.
