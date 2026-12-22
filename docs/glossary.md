# Project Glossary

Short explanations for project-specific pricing, architecture, testing, and
delivery terms. This is not a general Java or cloud glossary.

## Pricing and Migration

| Term | Plain-language explanation |
|---|---|
| Rounding contract | This project can round each line item or round the cart total. The selected rule can change the final amount by a minor unit. |
| FX quote | The input model stores a currency pair, rate, timestamp, and spread. Keeping the quote time makes an FX-related difference distinguishable from a pricing-rule difference. |
| FX skew | A shadow difference explained by different FX rates or quote times, rather than by a different discount or tax formula. |
| Characterization test | A test that records what the existing implementation actually does before changing it, including legacy behavior that may look unusual. |
| Shadow mode | The legacy result remains the served result while the new calculation runs for comparison. The shadow result must not delay the customer response. |
| Price divergence | A measured difference between two price results. This project does not treat a sample percentage as a confirmed external service-level target; a real gate needs a defined formula, denominator, sampling policy, and owner. |
| Canary rollout | Routing a small, deterministic share of traffic to the new path, checking results, and increasing exposure only when agreed signals are healthy. |
| Strangler migration | Replacing a monolith or legacy service a boundary at a time while the remaining functionality continues to run. |
| Migration bucket | The rollout unit. The real business meaning must be confirmed; this lab uses product categories as example buckets. |
| Kill switch | A control that forces routing back to legacy. The Spring adapter reads its shared value from PostgreSQL per request; the pure core also has an in-memory router for tests/demo. |
| Audit snapshot | This project stores an zimmutable copy of calculation inputs and the pricing explanation so a result can be inspected later. |
| Version-guarded upsert | The Kafka persistence example inserts or updates by key only when the incoming version is newer, so duplicate or stale events do not overwrite newer state. |

## Java and Application

| Term | Plain-language explanation |
|---|---|
| Spring Boot application and `pricing-core` | The root project is one Spring Boot deployable. `pricing-core` is a separate Gradle subproject for pricing logic that has no Spring/JPA dependencies. |
| Spring Batch reconciliation | The batch job reads candidate legacy/new totals, compares them, and writes reconciliation results; it is an offline example, not part of synchronous checkout. |
| Netflix DGS and GraphQL SDL | DGS serves the GraphQL schema defined in `src/main/resources/schema/pricing.graphqls`; that SDL file is the API contract, not generated from REST/OpenAPI. |
| Kafka and Avro contract | Kafka transports price-update events; the Avro schema in `src/main/resources/avro` defines their serialized shape. |
| Schema evolution | Changing the Avro event while keeping the producer and consumers that may be deployed at different versions compatible. |
| Envers and audit snapshot | Envers records revisions of mutable JPA entities. The separate immutable snapshot captures original calculation inputs; they answer different audit questions. |
| Flyway migration | A numbered SQL file under `src/main/resources/db/migration` changes the schema in order. Hibernate validates the resulting schema rather than creating it. |
| Testcontainers | The integration tests start disposable PostgreSQL/Kafka dependencies in containers; Docker is required to run those tests locally. |
| Karate | The project’s REST contract test uses `.feature` scenarios to describe HTTP requests and expected responses in a readable format. |
| Repeatable-read routing | The shared router reads bucket configuration and the global kill switch in one database transaction snapshot, avoiding a mixed decision if settings change during the read. |
| HikariCP transaction-boundary test | The test verifies the database transaction ends in the service layer before REST/GraphQL serialization, allowing the connection to return to the pool. |

## Quality and Observability Tools

| Term | Plain-language explanation |
|---|---|
| Checkstyle, Spotless, and SpotBugs | Different Gradle checks: Checkstyle checks configured source rules, Spotless enforces the Eclipse four-space formatter, and SpotBugs analyzes compiled bytecode for likely defects. |
| JaCoCo coverage gate | JaCoCo measures executed lines/branches. The current 90.01% line and branch gate is scoped to selected pricing-core classes; coverage alone does not prove test quality. |
| Micrometer Observation | The `pricing.routing` observation wraps a database-backed route decision and can feed both a timer metric and a trace span. |
| Low-cardinality metric tag | The routing metric tags only the bounded `bucket` value. It deliberately does not tag `orderId`, which could create a separate time series per order. |
| OpenTelemetry (OTel) and OTLP | OTel supplies vendor-neutral telemetry APIs; OTLP is the wire protocol used to export traces/metrics to a collector or backend. This project uses the Micrometer OTel bridge and OTLP endpoint settings. |
| Datadog Agent and OpenMetrics | The optional Agent Compose file scrapes `/actuator/prometheus` and accepts OTLP. Its API key is supplied through the environment, not stored in Compose. |

## Delivery and Cloud

| Term | Plain-language explanation |
|---|---|
| GitLab CI pipeline | `.gitlab-ci.yml` defines verify and container-build stages. The current Docker-in-Docker job requires a runner configured to allow that service. |
| GitOps and Argo CD | Kustomize describes Kubernetes resources; Argo CD is configured to reconcile a Git revision to a cluster. Argo CD deploys application/config, while business routing flags remain application data/config. |
| Kustomize base and overlay | `k8s/base` holds shared resources; `k8s/overlays/local` selects the local image tag. Environment-specific overlays for dev/stage are planned, not implemented yet. |
| ConfigMap restart behavior | ConfigMap supplies non-secret settings. This app does not hot-reload arbitrary environment variables; a pod-template change/rollout is needed to apply updated values. |
| Kubernetes Secret reference | Manifests refer to `pricing-db-credentials` by name/key but do not contain the database password. A real cluster still needs a secure process to create/sync that Secret. |
| Terraform provider lock | `.terraform.lock.hcl` pins the AWS provider version and checksums for Windows/Linux so CI and local validation use the same provider package. |
| Terraform state | Terraform’s record of which real resources correspond to configuration. It may contain sensitive values; keep it in a protected backend, not Git. |
| Aurora ACU and cost cap | The sample Aurora Serverless v2 cluster sets a low maximum ACU and one private writer to limit the exercise’s footprint. It can still incur charges while provisioned. |
| GitLab OIDC / ECR / EKS / External Secrets Operator | Planned cloud follow-up only; this snapshot has not configured GitLab-to-AWS federation, created ECR/EKS resources, or installed ESO. |
