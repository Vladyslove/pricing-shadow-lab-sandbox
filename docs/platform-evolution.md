# Platform Evolution: Reliable Integration Workflows

## Direction

This repository is a non-production engineering lab for designing and operating
reliable backend systems. Pricing remains an example domain, not the identity
or boundary of the platform.

The pricing example has a stateless pricing-engine service, while persistence
and orchestration remain in the API service. The lab now demonstrates a
tenant-scoped asynchronous workflow model for long-running operations such as
partner integrations, imports, webhook delivery, and reconciliation.
`workflow-core` remains framework-independent; SQS delivery is an optional
adapter in the API service.

The ranked framework, database, compute, broker, API, and language questions
are tracked in the
[architecture investigation roadmap](architecture-investigation-roadmap.md).
Those investigations do not authorize migrations or cloud provisioning.

## What exists today

- `pricing-engine-service` hosts `pricing-core` and demonstrates exact
  financial arithmetic and shadow comparison.
- `pricing-engine-quarkus` is a local-only framework benchmark for the
  stateless engine; it is not published or deployed.
- The persistence/orchestration Spring Boot service demonstrates
  REST/OpenAPI, GraphQL, PostgreSQL, Kafka/Avro, batch reconciliation, health
  checks, and optional OTLP instrumentation.
- `workflow-core` provides transport-neutral tenant-scoped execution rules.
  The Spring Boot persistence service now adds durable intake/outbox storage
  and an optional, disabled-by-default SQS publisher and worker.
- The workflow API remains internal-only and caller-supplied tenant IDs are
  not authenticated identity. No AWS queue or worker deployment is included.

## Architecture principles

1. **Require a concrete service boundary.** Pricing is split here to
   demonstrate independent deployment and an internal REST contract. Keep
   other capabilities modular until separate scaling, ownership, security, or
   availability requirements justify their own network failure modes.
2. **Make tenant scope explicit.** Persist workflow identity with a unique
   constraint on `(tenant_id, idempotency_key)`. Enforce tenant filtering in
   every read and update, and test cross-tenant access denial.
3. **Commit state and outbound intent atomically.** Persist execution updates
   and outbox records in one database transaction. A publisher can deliver
   outbox records at least once; consumers must be idempotent.
4. **Separate business state from transport.** SQS, Kafka, HTTP callbacks, and
   batch runners are adapters. They must not define the workflow state machine.
5. **Bound failure and load.** Use explicit attempt limits, capped backoff with
   jitter, dead-letter handling, payload limits, and admission controls.
6. **Observe outcomes, not identifiers.** Instrument queue age, attempt count,
   completion/failure rates, and duration. Do not use tenant IDs, execution
   IDs, URLs, or exception messages as metric labels.
7. **Make operations reversible.** Terraform plans remain visible in GitHub
   Actions and Apply remains behind an environment approval. GitOps promotion
   uses immutable image references and reversible manifest changes.

## Capability roadmap

### 1. Durable workflow API

Add persistence for execution state and a unique tenant/idempotency key.
Expose an asynchronous command endpoint that returns an execution reference.
The same tenant/key with the same request fingerprint returns the existing
execution; reuse with a different fingerprint returns a conflict. Record
correlation IDs and sanitized failure codes, never raw request secrets.

### 2. Transactional outbox and worker

Write the state transition and outbox event in one transaction. Publish
at-least-once and make the worker idempotent. Include event schema version,
tenant scope, execution ID, attempt number, trace context, and occurrence time.
Test crash windows: database commit before publish, publish before marking sent,
duplicate delivery, stale retry, and concurrent claims.

### 3. Transport comparison

- **SQS** is the initial AWS-native choice for independent work items: visibility
  timeout, redrive policy, and a dead-letter queue provide useful operational
  exercises without operating Kafka brokers.
- **Kafka** remains in the project as the event-stream option for retained,
  replayable, ordered partition logs and multiple independent consumers.
- **SNS** is a fan-out adapter when one event must notify multiple destinations;
  it is not the durable workflow state store.

Choose a transport per delivery and replay requirement rather than forcing every
use case through one broker.

**Phase 52 result:** SQS Standard is selected for independent workflow jobs.
The persistence service has an optional, disabled-by-default publisher and
worker for `PRICE_RECALCULATION`; Kafka remains the price-update event stream.
The worker is at-least-once and uses a database inbox keyed by stable event ID.
LocalStack and PostgreSQL Testcontainers cover successful handling, duplicate
delivery, handler retry, and DLQ redrive. No AWS queues, IAM roles, or deployed
workloads were created. See ADR 0032.

### 4. Observability

Keep application instrumentation vendor-neutral with OpenTelemetry and export
only bounded-cardinality metrics, traces, and a deliberately sampled set of
logs. Start with a free managed tier or a local Grafana stack; compare measured
usage before selecting a paid product. Keep AWS infrastructure signals in
CloudWatch where that is simpler.

**Phase 53 result:** The optional workflow adapter records bounded delivery
outcomes, accepted-to-first-attempt age, processing and publisher duration, and
PostgreSQL backlog gauges. OpenTelemetry observations use the existing 10%
sampling default; metrics and trace export remain disabled until endpoints and
secret references are valid. The Grafana dashboard and runbook are tracked, but
there is no live datasource or numeric workflow SLO. Those targets wait for a
repeatable local load baseline; no cloud resources or deployment changed.

### 5. Cloud delivery

Use the existing ECR, GitHub OIDC, Terraform plan/apply workflow, and Argo CD
examples as the delivery lab. First add and test the missing networking and
worker-capacity modules. Use a short-lived EKS cluster only for the Kubernetes
and Argo CD exercise; delete it after validation. If the goal is only a reachable
HTTP API, compare an ECS/Fargate or App Runner deployment instead of paying for
an always-on Kubernetes control plane.

## Observability options

Published plan details checked on 2026-12-23; availability and usage allowances
can change, and free tiers still have limits:

| Option | Current published allowance/price | Fit for this lab |
| --- | --- | --- |
| Grafana Cloud Free | $0; 10k active metric series/month, 50 GB/month each for logs and traces, 14-day retention | Selected for the metrics-only exercise. Keep ingestion/cardinality within quotas. |
| New Relic Free | $0; 100 GB/month ingest, one full-platform user, unlimited basic users | Viable alternative for a broad all-in-one UI. Review data retention and feature limits in the account. |
| Amazon Managed Grafana | Five-user 90-day free trial; afterward at least one $9/month active editor per workspace, viewers $5/user/month | Convenient AWS IAM integration, but more expensive than Grafana Cloud Free for a solo lab. |
| CloudWatch | Many AWS service basic metrics are included; detailed metrics, application logs, custom metrics, and queries may be charged | Keep for AWS-native infrastructure signals; cap log retention and inspect usage. |

Grafana OSS is free software, but self-hosting it still consumes compute,
storage, and maintenance time. Amazon Managed Grafana and Grafana Cloud are
different hosted products with separate pricing.

## AWS cost and deployment guardrails

- The current AWS account is on the Free plan. The AWS console showed $100
  remaining at the last confirmed check; additional credits require eligible
  activities.
  Credits are temporary and do not mean every service is available on the Free
  plan.
- Standard EKS control-plane pricing is $0.10/cluster-hour (about $73 over
  730 hours), before worker nodes, load balancers, storage, addresses, or logs.
  Extended Kubernetes version support is $0.60/cluster-hour total.
- Argo CD is open source when self-installed into the cluster. AWS EKS
  Capabilities can add separate Argo CD capability/application charges; do not
  use the managed capability for the initial learning exercise.
- NAT Gateway has a fixed hourly charge plus processing/data transfer. Avoid
  it unless private egress is a deliberate requirement; gateways continue to
  cost money while idle.
- Private ECR storage is $0.10/GB-month; new eligible customers currently have
  500 MB/month of private storage free for one year.
- SQS includes one million requests/month in its published Free Tier. DynamoDB
  currently lists 25 GB and baseline provisioned capacity in its Free Tier.
  Confirm account eligibility and plan restrictions before using these limits.
- AWS Budget alerts notify; they do not stop resources. Preserve the existing
  $5/$15/$20 notification thresholds and inspect AWS Billing/credits.
- Never run `terraform apply` from an unreviewed branch. A manual GitHub Plan
  should show the exact actions; approve only the intended changes.

## Current deployment state

- One EKS cluster, one `c7i-flex.large` node, EBS CSI, and self-managed Argo CD
  are running in `eu-north-1`.
- Dev and stage run the persistence service, pricing engine, and PostgreSQL
  with healthy probes and bound 5 GiB gp3 volumes. Stage was manually synced
  after dev.
- Both images use immutable ECR tags. The RestClient startup fix has been
  re-promoted to both environments.
- Current resource requests are about 1500m CPU and 2244 MiB memory on the
  single node; actual memory metrics are unavailable.
- Services remain internal `ClusterIP` resources; use local port-forwarding.
  Do not add a public load balancer for this exercise.
- The node group is fixed at one instance. Measure actual memory before adding
  replicas or increasing requests; the Kubernetes Metrics API is unavailable.

## Official references

- [Grafana Cloud pricing](https://grafana.com/pricing/)
- [New Relic pricing](https://newrelic.com/pricing)
- [Amazon Managed Grafana pricing](https://aws.amazon.com/grafana/pricing/)
- [AWS EKS pricing](https://aws.amazon.com/eks/pricing/)
- [AWS SQS pricing](https://aws.amazon.com/sqs/pricing/)
- [AWS DynamoDB pricing](https://aws.amazon.com/dynamodb/pricing/)
- [AWS NAT Gateway pricing](https://aws.amazon.com/vpc/pricing/)
- [AWS Free Tier](https://aws.amazon.com/free/)
