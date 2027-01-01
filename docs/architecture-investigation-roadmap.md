# Architecture Investigation Roadmap

**Status:** Proposed investigations; no technology migrations are approved by
this document.

The goal is to improve measurable system qualities without turning the lab
into a collection of unrelated technologies. Keep the current implementation
as the control until a bounded experiment shows a clear benefit.

## Verified baseline

- The repository uses Java 21 and Spring Boot 4.2.1. The API/persistence
  service and stateless pricing engine are separate deployables with
  independent Argo CD Applications; they share versioned Java contracts.
- `pricing-engine-quarkus` is a local benchmark-only sibling module. It is not
  included in image publishing or Kubernetes manifests; Spring Boot remains
  the deployed engine.
- PostgreSQL is the current runtime database in the dev and stage Kubernetes
  environments. The separate `terraform/aurora` module describes private
  Aurora PostgreSQL Serverless v2 with a 0.5–1 ACU range, but it has not been
  applied.
- GraphQL already exists as a schema-first SDL contract with Netflix DGS
  data fetchers and API tests. This is a review/quality topic, not a request
  to add GraphQL.
- Kafka and Avro already exist in the price-update integration. Integration
  tests use Embedded Kafka; ingestion is disabled by default. No Kafka broker
  is deployed by the Kubernetes manifests.
- EKS is the current cloud runtime. The repository does not currently define
  Lambda or Fargate workloads, and it contains no Go or Python service.

## Decision standard

A new framework, service, database, or compute platform must own a specific
workload and solve a demonstrated problem. Do not adopt a technology solely
to increase the number of items on the stack.

Evaluate each candidate against the same workload and record:

| Quality | Evidence to collect |
| --- | --- |
| Correctness | Contract compatibility, domain-result parity, and failure behavior |
| Performance | Throughput, p50/p95/p99 latency, startup time, CPU, and memory |
| Reliability | Timeout behavior, retries, duplicate delivery, recovery, and failure isolation |
| Security | Dependency findings, identity, authorization, network exposure, and secret handling |
| Scalability | Burst handling, concurrency limits, queue age, and time to scale |
| Operability | Health signals, useful telemetry, debugging effort, and runbook needs |
| Delivery | Build/test duration, image size, rollout, rollback, and contract evolution |
| Cost efficiency | Idle, normal, and peak monthly cost plus cost per useful operation |
| Maintainability | New operational concepts, ownership boundaries, and ecosystem fit |

Define numeric acceptance thresholds from the baseline before running a
comparison. Use the same contract, input mix, resource limits, and test
environment. Keep vendor-specific metrics bounded and do not send production
or personal data to a benchmark.

## Ranked investigation queue

### 1. Establish a baseline and non-functional scorecard

**Purpose:** Describe what the current lab needs before evaluating alternatives.

- Select one representative pricing request and one asynchronous/event flow.
- Record the current deployment shape, resource requests, available runtime
  metrics, startup behavior, API latency, failure behavior, and monthly AWS
  spend by service.
- Identify target needs for data durability, recovery, traffic variation,
  security boundaries, and operator effort.

**Deliverable:** A short baseline table and measurable acceptance criteria.
This is prerequisite work, not a production change.

### 2. Compare Spring Boot and Quarkus on the pricing engine

**Purpose:** Test the user's framework question without porting the whole
application or changing the live deployment.

- Use the stateless `pricing-engine-service` as the bounded comparison target;
  keep the persistence service, database, GraphQL, and Kafka out of the first
  experiment.
- Preserve the same HTTP contract and pricing results. Compare Spring Boot
  with Quarkus in JVM mode; treat a native executable as a separate optional
  experiment.
- Measure startup-to-ready, steady-state and peak memory, CPU, throughput,
  p50/p95/p99 latency, image size, build/test time, dependency security, and
  observability/debugging effort.
- Run repeated warm and cold tests with equal resource limits. Record the
  exact machine, JDK, container limits, load profile, and commands.

**Phase 43 result:** The local Quarkus 4.0.2.1 variant preserves the pricing
HTTP contract and passes the API, health, metrics, and coverage checks. Five
local runs per runtime used JDK 21.0.10, Gradle 9.9.0, `-Xms64m -Xmx512m`,
200 warmups, 1,000 measured requests, and concurrency 8 against
`POST /internal/v1/prices`.

| Measure | Spring Boot 4.2.1 | Quarkus 4.0.2.1 |
| --- | ---: | ---: |
| Startup to healthy endpoint | 8.892 s | 3.883 s |
| Working set after readiness | 219.2 MiB | 139.1 MiB |
| Median throughput | 593.25 req/s | 708.30 req/s |
| Median p50 latency | 10.005 ms | 9.342 ms |
| Median p95 latency | 29.329 ms | 27.303 ms |
| Median p99 latency | 72.286 ms | 52.280 ms |

The five-run throughput ranges overlapped (439.29–734.42 req/s for Spring;
490.56–877.39 req/s for Quarkus). Startup and working-set values are single
samples per runtime. This is a local Windows JVM experiment
without container CPU/memory limits; it does not establish production
capacity or cost. The Spring executable JAR was 23,876,728 bytes; the Quarkus
fast-jar directory was 24,792,714 bytes, so those package sizes are not
directly comparable.

**Decision:** Keep Spring Boot as the deployed baseline. Retain the Quarkus
module only as an isolated local experiment; do not publish or deploy it. Its
startup and working-set results are promising, but the noisy load results and
absence of container limits, security review, and deployment/rollback testing
do not justify migrating the live services. Revisit only with a repeatable
Linux/container comparison tied to a concrete capacity or cost target. See
[ADR 0024](adr/0024-keep-spring-after-quarkus-engine-benchmark.md).

### 3. Decide whether PostgreSQL should remain in Kubernetes or move to Aurora

**Current position:** PostgreSQL is in the dev/stage Kubernetes environments.
The Aurora module is optional infrastructure and has not been applied.

**Phase 44 result (read-only):**

- Dev and stage each run a single PostgreSQL 16 pod with a bound 5 GiB gp3
  volume. The StorageClass uses `reclaimPolicy: Delete`; this is persistent
  across pod restarts, not a managed backup/HA design.
- The read-only RDS inventory found no clusters or instances in the current
  `eu-north-1` region. The Aurora module has no local state. Its default region
  is `eu-central-1`, while the current EKS environment is in `eu-north-1`;
  future plans must explicitly select and verify their target region. Live
  inventory in the module's default region was not confirmed.
- The module requires an existing VPC and two private subnets; the current
  EKS foundation defines public subnets only. It provisions one writer,
  defaults to 0.5–1 ACU, one-day backup retention, no deletion protection, and
  no final snapshot.
- Current app credentials come from per-environment Secrets Manager keys. The
  Aurora module exposes an AWS-managed master secret but does not create a
  least-privileged app database user or wire that secret into External Secrets.
- AWS Price List snapshot for `eu-north-1` on 2026-12-26: Serverless v2
  Standard compute is $0.14/ACU-hour, storage is $0.11/GB-month, and Standard
  I/O is $0.00000021 per I/O. At 730 hours/month, the module's 0.5–1 ACU range
  costs approximately $51.10–$102.20/month for compute alone
  ($1.68–$3.36/day), before storage, I/O, backups, or transfer.
- ADR 0023's EKS estimate is about $4.79/day and is not an AWS invoice.
  Moving PostgreSQL would not remove the fixed EKS node or control-plane cost
  while the API and engine remain there, so Aurora is currently additive.

**Decision:** Keep the current Kubernetes PostgreSQL for the lab and do not
apply Aurora now. Revisit if measured
durability, recovery, or operational needs justify its additional cost.
Before any future plan, design private subnet connectivity, least-privileged
application credentials, backup/deletion guardrails, and a restore/failover
test. The current 0.5 ACU minimum does not auto-pause; AWS requires a zero
minimum for auto-pause, which adds resume latency. No Aurora plan or apply ran.
See [ADR 0025](adr/0025-keep-postgresql-for-current-lab.md).

### 4. Compare EKS, ECS Fargate, Lambda, and EC2 for each workload

These are different execution models, not a single linear scale:

- **Lambda** fits short, bounded, event-driven work with variable demand. Test
  cold-start sensitivity, execution limits, database connection management,
  and retry/idempotency behavior.
- **ECS Fargate** runs containers without managing EC2 worker nodes. It can
  host long-lived services or on-demand tasks and is billed for allocated
  resources over runtime; it is not the same as function-based Lambda.
- **EKS Fargate** still uses EKS and therefore does not remove the EKS control
  plane charge. **ECS Fargate** can avoid that control plane when Kubernetes
  is not a requirement.
- **EC2** can be more cost-efficient for steady utilization but requires
  capacity, patching, and host operations. The existing EKS node group is
  already EC2-backed.

**Decision gate:** Model idle, normal, and peak workloads in the AWS Pricing
Calculator for the current region. Compare end-to-end cost, latency, scaling,
security, and failure handling. Do not migrate the API or engine until a
specific workload profile and rollback plan support it.

**Phase 45 result (read-only):** Retain EKS for the current lab. The cluster
is active in `eu-north-1`, with one fixed `c7i-flex.large` node and six
ready pods across dev/stage. The API, engine, and PostgreSQL use resource
requests of 200m/256Mi, 200m/256Mi, and 100m/256Mi respectively. No traffic
volume or pod-usage metrics are available.

- Public price-list inputs for `eu-north-1`: EKS standard control plane
  $0.10/cluster-hour; `c7i-flex.large` Linux on-demand $0.09077/hour; ECS
  Fargate x86 Linux $0.0445/vCPU-hour and $0.0049/GB-hour.
- EKS control plane plus one EC2 node is about $139.26/month for compute,
  before storage, logs, IPs, and data transfer. ADR 0023's broader estimate is
  about $4.79/day; it is not an actual bill.
- Moving only the four API/engine tasks to ECS Fargate at the minimum
  0.25-vCPU/0.5-GB task size is about $39.64/month for task compute. Since
  PostgreSQL would remain on EKS, this is additive; the existing EKS cluster
  and worker would still be required. Current PostgreSQL is also exposed only
  through a Kubernetes `ClusterIP`, so ECS needs a new private connectivity
  design.
- EKS Fargate keeps the EKS control-plane charge. Current pod requests and
  limits differ, while EKS Fargate requires them to match; it adds 256 MiB
  per pod and rounds to supported task sizes. The current database uses an
  EBS gp3 PVC; EKS Fargate's persistent-volume path is static EFS, not a
  drop-in match.
- An illustrative Lambda profile of 1M invocations/month at 128 MiB and 50 ms
  is about $0.30 for requests and execution before API Gateway, logs, network,
  or free-tier/credits. No current traffic profile justifies treating this as
  a forecast.
- One `c7i-flex.large` EC2 instance is about $66.26/month for compute, but
  replacing EKS would give up Kubernetes/Argo and add host-management work.

**Decision:** Keep EKS for the current Kubernetes/Argo learning workload. Do
not move only the API/engine to Fargate while the database and fixed EKS
resources remain. Consider Lambda for a future short-lived, asynchronous
worker after a real queue/workflow exists. No Terraform plan/apply or
infrastructure changes were made. See
[ADR 0026](adr/0026-keep-eks-for-current-service-runtime.md).

### 5. Deepen Kafka experience through a bounded local workflow

Kafka/Avro are already represented in the application and integration tests.
The next useful question is how they support a durable asynchronous workflow,
not whether to deploy another broker into EKS.

- Connect a minimal local/test broker to a transactional-outbox or
  tenant-scoped workflow exercise only after its persistence boundary exists.
- Exercise schema evolution, duplicate/out-of-order delivery, replay,
  idempotent consumption, retry/DLQ behavior, and observability.
- Compare Kafka with SQS for independent work delivery. Prefer Kafka when
  retained/replayable streams or multiple independent consumers are real
  requirements; do not force every job through Kafka.

**Phase 46 result (local/test only):** The persistence service now writes an
applied price event to a PostgreSQL outbox in the same transaction as its
version-guarded upsert. A conditional publisher sends the existing Avro payload
to a separate `price-update-applied` topic, with leases, bounded exponential
retry, a database dead-letter state, and explicit replay. The feature flag is
off by default. Testcontainers PostgreSQL and Embedded Kafka exercise the
workflow; no Kafka broker, Kubernetes change, Terraform change, or image
promotion was made.

**Phase 55 result (local/test only):** The outbox integration test now uses an
ephemeral Apache Kafka Testcontainers broker and PostgreSQL Testcontainers.
It verifies that the stable outbox event ID is the Kafka record key and decodes
the published bytes with the existing Avro contract. The inbound consumer test
continues to use Embedded Kafka. No persistent broker, AWS resource,
Kubernetes change, Terraform change, or image promotion was made. See
[ADR 0035](adr/0035-test-outbox-against-ephemeral-kafka.md) and the
[local exercise runbook](runbooks/kafka-outbox-local.md).

**Decision gate:** Keep the broker local/test-only until the workload,
operational model, retention needs, and cost are justified.

**Decision:** Keep this outbox as a local learning slice. Do not add a Kafka
workload to EKS until a real downstream consumer and its retention, security,
monitoring, recovery, and cost requirements are defined. See
[ADR 0027](adr/0027-transactional-price-update-outbox.md).

### 6. Review GraphQL/DGS instead of adding another API stack

GraphQL and DGS already exist. Review the current SDL, query behavior,
authorization, error shape, DataLoader/N+1 behavior, query depth/complexity
limits, and schema compatibility. Evaluate another GraphQL implementation
only if a concrete limitation is found.

**Phase 47 result:** The schema has one read-only lookup and a small nested
`Money` value; there are no collections or entity relationships, so DataLoader
is not currently needed. Existing tests cover the successful response shape
only. No application-level authentication, explicit GraphQL error mapping,
query complexity/alias budget, or schema compatibility gate was found. The
Kubernetes API Service is `ClusterIP`; no public ingress is defined in the
manifests. Focused Testcontainers tests were skipped because Docker was
unavailable, so error behavior and runtime authorization were not verified.
No representative GraphQL workload or performance baseline exists.

**Decision:** Keep DGS and the current schema-first contract; there is no
measured benefit or concrete limitation supporting a replacement stack.
Before public exposure or schema growth, add and test authentication and
authorization, safe error mapping, query/alias budgets, and schema
compatibility checks. Add DataLoader only if relationship lookups require it.
This review makes no runtime or deployment changes. See
[ADR 0028](adr/0028-keep-dgs-for-current-graphql-contract.md).

**Phase 57 result:** Malformed calculation UUIDs now return a stable
`BAD_REQUEST` GraphQL error without exposing the parser exception or submitted
ID. Valid GraphQL responses and the REST contract remain unchanged. This does
not add authentication, query-resource limits, or schema compatibility checks;
the endpoint remains internal-only.

**Phase 59 result:** GraphQL Java now rejects operations whose computed query
complexity exceeds 100, including wide alias-heavy lookups. The limit is a
bounded request guard, not an authenticated quota or measured SLO. Authentication
and schema compatibility checks remain open before public exposure.

### 7. Consider Go or Python only for a justified bounded service

The existing API and pricing engine are Java services. Do not add a Go/Python
service only to create a polyglot stack. First identify a workload with a
clear independent scaling, security, performance, or operational boundary.

If one emerges, prototype it locally and use a language-neutral, versioned
contract such as OpenAPI or Avro rather than sharing Java-only classes. Require
its own tests, build, dependency scanning, telemetry, deployment, rollback,
and measured benefit before promoting it to a deployed service.

## Phase boundaries

- Work on one investigation at a time; each ends with a written
  keep/adopt/defer decision and evidence.
- An investigation is not an implementation authorization. Accepted ADRs,
  cost estimates, security review, and rollback plans precede migrations.
- Keep existing service boundaries, database, and cloud resources unchanged
  during local experiments.
- Any AWS apply remains a separately reviewed, approval-gated operation.
