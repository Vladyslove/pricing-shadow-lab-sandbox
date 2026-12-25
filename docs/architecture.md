# Architecture Overview

## Runtime Shape

The repository is a modular monolith with one Spring Boot deployable and
separate pure-Java Gradle subprojects:

- `pricing-core`: pricing models, rounding, calculations, migration routing,
  FX cache, and shadow comparison.
- `workflow-core`: tenant-scoped asynchronous execution state, attempt bounds,
  retry scheduling, and terminal outcomes.
- Root application adapters: REST/OpenAPI, GraphQL, PostgreSQL persistence,
  Kafka/Avro, and Spring Batch.

Application adapters depend on the pure domain modules; the cores do not
depend on Spring, persistence, Kafka, or batch frameworks. The workflow module
is a domain foundation and is not yet connected to a persistence store, API,
or queue. ArchUnit tests enforce the pricing-core package boundaries and
prevent cycles.

## Price Calculation Path

1. A request is validated and mapped to an immutable pricing input.
2. The pricing core calculates base, discount, tax, FX conversion, and final
   total using explicit decimal and rounding rules.
3. An audit snapshot records inputs and the rules used for the calculation.
4. The shadow comparator classifies differences between the legacy and new
   calculation results.
5. A routing policy chooses the legacy or new route and can request shadow
   execution.

The lab models these behaviors for testing and learning. It does not process
real orders or customer payments.

## Contracts and Persistence

- REST contract: Springdoc-generated OpenAPI at `/v3/api-docs`.
- GraphQL contract: `src/main/resources/schema/pricing.graphqls`.
- Kafka event contract: `src/main/resources/avro/price-update-event.avsc`.
- Database schema: Flyway migrations under `src/main/resources/db/migration`.
- Price calculation revisions: Hibernate Envers.
- Immutable calculation inputs and outcomes: audit snapshot tables.

## Runtime Routing Configuration

The current Spring application reads bucket mode/canary percentage and the
global kill switch from PostgreSQL for each routing decision in a
repeatable-read transaction. The core also has an in-memory router for unit
tests and the CLI demo.

The Kubernetes manifests are an initial local example. Separate versioned
configuration for multiple environments and GitOps-managed flag promotion are
planned follow-up work; they are not yet implemented.

## Observability and Delivery

The application exposes health, metrics, and Prometheus endpoints through
Actuator. Routing creates a Micrometer Observation with a bounded `bucket` tag;
order identifiers are not metric labels. OTLP tracing is configurable, and
Datadog Agent configuration is optional. Workflow telemetry should use bounded
status/operation labels; tenant IDs, idempotency keys, execution IDs, URLs, and
free-form failure text must not become metric dimensions.

GitLab CI runs Gradle verification and builds the container image. Kubernetes
manifests, Terraform, and the Datadog Agent file are learning assets and have
not all been applied to live cloud infrastructure.

See [`platform-evolution.md`](platform-evolution.md) for the domain-neutral
workflow direction, telemetry comparison, and staged cloud roadmap.
