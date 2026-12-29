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

- A pure-Java `pricing-core` Gradle subproject for pricing calculations,
  legacy behavior, shadow comparison, and FX concerns.
- `pricing-engine-service`, a stateless Spring Boot service hosting
  `pricing-core` behind an internal REST/JSON API.
- `pricing-contracts`, a Java module defining request and result records shared
  across the engine and persistence services.
- A framework-independent `workflow-core` for tenant-scoped workflow identity,
  bucket routing, guarded state transitions, bounded attempts, jittered
  backoff, and dead-letter outcomes. The persistence service also exposes an
  internal durable workflow intake API with tenant-scoped idempotency and an
  atomic outbox; delivery adapters remain future work.
- Explicit decimal rounding, currency handling, tax modes, discounts, FX quotes,
  audit records, and deterministic shadow comparisons.
- A Spring Boot persistence/orchestration service with REST/OpenAPI, GraphQL,
  PostgreSQL/Flyway, Envers, Kafka/Avro, and Spring Batch examples. Its
  calculation endpoint calls the engine before persisting.
- PostgreSQL-backed bucket routing by default, plus version-controlled
  `dev` and `stage` profile flags that apply on application restart.
- Micrometer observations, Actuator metrics, OTLP tracing configuration, and
  optional Grafana Cloud metrics export.
- Docker and Kubernetes/Kustomize/Argo CD deployment examples, plus a
  cost-bounded Terraform Aurora module.

## Architecture

```text
pricing-shadow-lab
  REST/GraphQL, routing, persistence, batch
                    |
               REST/JSON
                    v
pricing-engine-service ------> pricing-core
         ^                         |
         +----- pricing-contracts -+
```

The root Gradle project is the persistence/orchestration service. It stores
prices and audit snapshots, coordinates batch reconciliation, and keeps
database-backed bucket routing through `workflow-core`. The stateless engine
calculates new or legacy prices and classifies shadow differences. In shadow
mode the API serves legacy and returns the diff. Both services use records from
`pricing-contracts`; only the engine includes `pricing-core` at runtime.
Dev/stage image promotion remains a reviewed Git change after each image is
published.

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

## Repository Boundaries

The application and Terraform currently share one GitHub repository. The API
and pricing engine are separate deployables with independent Argo CD
Applications; Terraform lives under `terraform/` and uses a dedicated
GitHub Actions workflow, separate plan/apply roles, and the foundation S3 state
key `foundation/terraform.tfstate`.

The bootstrap root starts with local state because it creates the state bucket;
the documented migration moves it to the separate S3 key
`bootstrap/terraform.tfstate`. The bucket has versioning, encryption, and
native lock-file support.

The current recommendation is to keep this monorepo for now. A separate
Terraform repository would add cross-repository coordination; revisit it if
infrastructure gains separate owners, access policies, or release cadence.
Moving the workflow would require updating its GitHub OIDC trust and repository
variables, while the existing foundation state can remain in S3.

The GitOps manifests also remain here under `k8s/`. The image-publishing
workflow filters out Kubernetes-only changes, while each Argo CD Application
watches its own path on `main`. Changing a ConfigMap or image pin therefore
does not trigger the automatic Java image build; dev auto-syncs and stage waits
for manual sync. A separate GitOps repository is worth considering only for
distinct ownership, access, or approval boundaries. An Argo CD `AppProject` is
a separate permissions object, not a separate GitHub repository.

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
Spotless, SpotBugs, and JaCoCo coverage verification for `pricing-core`,
`workflow-core`, and `pricing-engine-service`. PostgreSQL/Kafka integration
tests use Testcontainers.
The price-update outbox integration test uses an ephemeral Apache Kafka
Testcontainers broker; see
[`docs/runbooks/kafka-outbox-local.md`](docs/runbooks/kafka-outbox-local.md).

## GitHub Actions Gradle Verification

`.github/workflows/gradle-verify.yml` runs `./gradlew --no-daemon clean check`
on pull requests targeting `main` and pushes to `main`. The Ubuntu runner
provides Docker for Testcontainers; Java test and JaCoCo reports are uploaded
as a short-lived artifact. This validation job has read-only repository
permissions and does not publish images or use AWS credentials.

## Local Application Configuration

The Spring application expects PostgreSQL settings through environment
variables. Kafka is disabled by default.

```text
PRICING_DB_URL
PRICING_DB_USER
PRICING_DB_PASSWORD
PRICING_KAFKA_ENABLED=false
PRICING_OUTBOX_ENABLED=false
PRICING_ENGINE_BASE_URL=http://localhost:8081
PRICING_WORKFLOW_SQS_ENABLED=false
```

Run the engine with `:pricing-engine-service:bootRun` on port 8081. The
persistence/orchestration service starts with `.\gradlew.bat bootRun` and still
requires PostgreSQL. Configure `PRICING_ENGINE_BASE_URL` to point it at the
engine. The pure-Java CLI demo is available with `.\gradlew.bat :pricing-core:run`.
The price-update outbox is opt-in; when enabled it publishes only successfully
applied updates to `price-update-applied`. Its integration test uses an
ephemeral Kafka Testcontainers broker and PostgreSQL; the inbound consumer test
uses Embedded Kafka. Neither is an EKS broker.

## Durable Workflow API

The internal `POST /api/workflows` endpoint accepts a versioned JSON envelope:

```json
{
  "tenantId": "tenant-1",
  "idempotencyKey": "request-42",
  "workflowType": "PRICE_RECALCULATION",
  "schemaVersion": 1,
  "payload": {
    "orderId": "order-42"
  }
}
```

A new submission returns `202 Accepted`. Repeating the same tenant, key,
workflow type, schema version, and canonical JSON payload returns the original
execution ID without creating another outbox row. Reusing the key with changed
content returns `409 Conflict`. Read status with
`GET /api/workflows/{executionId}?tenantId=tenant-1`; a tenant mismatch returns
`404 Not Found`.

Execution state and a `WORKFLOW_ACCEPTED` outbox event commit in one PostgreSQL
transaction. When `PRICING_WORKFLOW_SQS_ENABLED=true`, the outbox publisher
sends the event to the configured SQS Standard queue. The worker handles
`PRICE_RECALCULATION` by calling the pricing engine, persisting the result, and
marking the execution `SUCCEEDED` in one database transaction. A database inbox
keyed by event ID prevents duplicate SQS deliveries from persisting the result
twice.

Handler failures are retried with bounded jittered delay through SQS message
visibility. Configure each environment's queue with `maxReceiveCount=5` and
its own dead-letter queue; the worker marks an execution dead-lettered on its
terminal attempt and leaves the message for SQS to move to that DLQ. Dev and
stage queues and Pod Identity roles are isolated from each other. The outbox
publisher has its own bounded retry and a database dead-letter/replay service.
Queue URLs come from the matching environment ConfigMap. No AWS queue is
created by the application or this code-only phase. Local integration tests use
a temporary LocalStack SQS emulator, not AWS.

SQS transport remains off by default. Optional EKS queue/DLQ and Pod Identity
manifests/Terraform are now defined but have not been applied or enabled. Kafka
remains the price-update event stream and is not used for workflow jobs. The
API remains `ClusterIP`-only; `tenantId` is a caller-supplied
idempotency/data-scope value, not an authenticated identity. Do not expose
this endpoint publicly without authentication and tenant identity from a
verified principal.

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

The `dev` and `stage` overlays use separate namespaces and immutable image
tags. The GitHub Actions workflow publishes both images to ECR using repository
variables `AWS_REGION`, `AWS_ECR_PUSH_ROLE_ARN`, and `ECR_REPOSITORY`; the AWS
role is restricted to the `main` branch. Engine image tags use the
`engine-sha-` prefix in the same ECR repository. Update overlay tags through a
reviewed Git change. Argo CD auto-syncs `dev`; `stage` requires an explicit
sync. Both overlays expect a preconfigured External Secrets Operator
`ClusterSecretStore` named `aws-secrets-manager`.

Each environment's aggregate overlay still renders both services, but Argo CD
uses separate API and engine paths and Applications. The API Application owns
the API, PostgreSQL, and namespace; the engine Application owns only the
stateless pricing engine. This allows independent service sync and rollback
while keeping one Git repository. See
[`docs/37_PHASE_INDEPENDENT_ARGO_APPLICATIONS.md`](docs/37_PHASE_INDEPENDENT_ARGO_APPLICATIONS.md).
The cloud service Applications are restricted by the Argo CD `pricing-lab-services`
AppProject; see
[`docs/41_PHASE_ARGO_PROJECT_BOUNDARY.md`](docs/41_PHASE_ARGO_PROJECT_BOUNDARY.md).

Grafana Cloud Free can receive application metrics directly over OTLP; no
collector workload is added to EKS. Export remains disabled until the stack
endpoint and namespaced authorization Secret are provisioned. See
[`docs/38_PHASE_GRAFANA_CLOUD_METRICS.md`](docs/38_PHASE_GRAFANA_CLOUD_METRICS.md).

Terraform pull requests run formatting, validation, and mocked tests without
AWS credentials. A manual workflow dispatch from `main` displays a saved plan
before an environment-approved apply. See
[`docs/cloud-deployment-plan.md`](docs/cloud-deployment-plan.md) for the
one-time OIDC bootstrap, state migration, and GitHub Environment setup.

## Observability

Actuator exposes local health and Prometheus metrics. Grafana Cloud is the
selected hosted exercise for metrics-only OTLP export; it remains disabled until
its endpoint and authorization Secret are configured. See
[`docs/cloud-deployment-plan.md`](docs/cloud-deployment-plan.md) before enabling
remote export.

The optional SQS workflow adapter adds bounded delivery metrics, backlog gauges,
and sampled OpenTelemetry observations. Import the
[workflow dashboard](observability/grafana/workflow-operations-dashboard.json)
and follow the [workflow operations runbook](docs/runbooks/workflow-operations.md)
when a Prometheus-compatible data source is available. The dashboard reports
SLIs only; numeric workflow SLOs wait for a measured local load baseline.

The EKS SQS delivery path is opt-in and remains disabled in dev/stage. Its
queue/DLQ, Pod Identity, Terraform workflow gates, and prerequisites are
documented in [`docs/runbooks/workflow-sqs-eks.md`](docs/runbooks/workflow-sqs-eks.md).

## Optional AWS Exercise

`terraform/aurora` validates a private, encrypted Aurora Serverless v2 setup
inside an existing VPC. Terraform tests use a mocked AWS provider and do not
create cloud resources. Review current regional pricing before any manual
provisioning; destroy disposable resources when finished.

## License

This project is available under the [MIT License](LICENSE).
