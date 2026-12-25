# Integration Reliability Lab

A Java 21 / Spring Boot engineering lab for reliable modular backend and
integration systems. It explores tenant-scoped workflows, idempotency, bounded
retries, event delivery, observability, and controlled cloud delivery. Pricing
migration remains one example domain, not the platform's identity.

This is a personal learning project, not a production service. It is not
connected to real customers or transactions and does not claim production
migration experience. It contains no customer-specific source documents and is
not affiliated with any company, sports team, or marketplace.

The commit history is a curated sequence of functional learning milestones
reconstructed from the project snapshot. Commit dates are the dates this public
history was assembled, not claims about the original development timeline.

Some examples may use RM (Real Madrid) and GSW (Golden State Warriors) as
playful placeholder labels. This project is not affiliated with either team.

## What It Demonstrates

- A pure-Java `pricing-core` Gradle subproject for money, pricing, migration,
  shadow comparison, and FX concerns.
- A framework-independent `workflow-core` for tenant-scoped workflow identity,
  guarded state transitions, bounded attempts, jittered backoff, and
  dead-letter outcomes. Persistence and queue adapters are future work.
- Explicit decimal rounding, currency handling, tax modes, discounts, FX quotes,
  audit records, and deterministic shadow comparisons.
- A Spring Boot application with REST/OpenAPI, GraphQL, PostgreSQL/Flyway,
  Envers, Kafka/Avro, and Spring Batch examples.
- PostgreSQL-backed bucket routing by default, plus version-controlled
  `dev` and `stage` profile flags that apply on application restart.
- Micrometer observations, Actuator metrics, OTLP tracing configuration, and
  optional Datadog Agent configuration.
- Docker and Kubernetes/Kustomize/Argo CD deployment examples, plus a
  cost-bounded Terraform Aurora module.

## Architecture

```text
REST / GraphQL / PostgreSQL / Kafka / Batch adapters
                |                       |
                v                       v
          pricing-core            workflow-core
```

The root Gradle project is the Spring Boot application. `pricing-core` contains
framework-independent pricing and shadow logic; `workflow-core` contains
framework-independent asynchronous workflow rules. The repository targets one
deployable modular monolith; Kubernetes and cloud manifests are learning
examples, not evidence of a verified production deployment.

See [`docs/architecture.md`](docs/architecture.md),
[`docs/roadmap.md`](docs/roadmap.md),
[`docs/glossary.md`](docs/glossary.md), and the
[`docs/adr`](docs/adr/README.md) decision records.
The curated implementation history and measured checks are tracked in
[`docs/verification-log.md`](docs/verification-log.md).
The staged non-production cloud plan is documented in
[`docs/cloud-deployment-plan.md`](docs/cloud-deployment-plan.md), and the
domain-neutral evolution direction is in
[`docs/platform-evolution.md`](docs/platform-evolution.md).

## Build and Tests

Requirements: Java 21 and Docker for Testcontainers-backed integration tests.

```powershell
.\gradlew.bat clean check
```

On Linux or macOS:

```shell
chmod +x gradlew
./gradlew --no-daemon clean check
```

`check` runs tests and the configured quality gates, including Checkstyle,
Spotless, SpotBugs, and the `pricing-core` JaCoCo coverage verification.
PostgreSQL/Kafka integration tests use Testcontainers.

## GitLab CI

`.gitlab-ci.yml` runs `clean check`, publishes test/coverage reports, and builds
the container image. Its Docker-in-Docker service requires a GitLab runner that
permits privileged Docker services; if the selected runner does not, configure
a rootless builder instead.

## Local Application Configuration

The Spring application expects PostgreSQL settings through environment
variables. Kafka is disabled by default.

```text
PRICING_DB_URL
PRICING_DB_USER
PRICING_DB_PASSWORD
PRICING_KAFKA_ENABLED=false
```

Never commit credentials, real customer data, database dumps, Terraform state,
or generated plans.

## Container and Kubernetes Examples

Build the image with `docker build`. The local Kustomize overlay can be rendered
without a cluster:

```shell
kubectl kustomize k8s/overlays/local
```

The Argo CD Application points to this GitHub repository. Kubernetes Secrets
must be created in the target cluster; credentials are not included in
manifests.
The sample PostgreSQL volume uses `emptyDir` and loses data when its pod is
recreated, so it is only suitable for a disposable local exercise.

The `dev` and `stage` overlays use separate namespaces and commit-SHA image
tags. The GitHub Actions workflow publishes images to ECR using repository
variables `AWS_REGION`, `AWS_ECR_PUSH_ROLE_ARN`, and `ECR_REPOSITORY`; the AWS
role is restricted to the `main` branch. Update an overlay's image tag through
a reviewed Git change. Argo CD auto-syncs `dev`; `stage` requires an explicit
sync. Both overlays expect a preconfigured External Secrets Operator
`ClusterSecretStore` named `aws-secrets-manager`.

Terraform pull requests run formatting, validation, and mocked tests without
AWS credentials. A manual workflow dispatch from `main` displays a saved plan
before an environment-approved apply. See
[`docs/cloud-deployment-plan.md`](docs/cloud-deployment-plan.md) for the
one-time OIDC bootstrap, state migration, and GitHub Environment setup.

## Optional Datadog Exercise

`compose.datadog.yml` reads `DD_API_KEY` from the process environment and does
not contain a key. Configure it only in a local shell or secret manager. The
application's OTLP and Prometheus endpoints support local inspection; a live
Datadog account is optional. For direct remote export, set
`OTEL_TRACING_ENABLED=true`, `OTEL_METRICS_ENABLED=true`,
`OTEL_EXPORTER_OTLP_TRACES_ENDPOINT`,
`OTEL_EXPORTER_OTLP_METRICS_ENDPOINT`, and supply `DD_API_KEY` from an external
secret source. Both exporters are disabled by default.

## Optional AWS Exercise

`terraform/aurora` validates a private, encrypted Aurora Serverless v2 setup
inside an existing VPC. Terraform tests use a mocked AWS provider and do not
create cloud resources. Review current regional pricing before any manual
provisioning; destroy disposable resources when finished.

## License

This project is available under the [MIT License](LICENSE).
