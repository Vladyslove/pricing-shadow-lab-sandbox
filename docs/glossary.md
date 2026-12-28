# Project Glossary

This is the single English glossary for abbreviations and terms used in the
project's code, tests, documentation, Terraform, and Kubernetes manifests.
Definitions describe this lab; they do not imply production experience.

## Acronyms and Abbreviations

| Term | Expansion and project meaning |
|---|---|
| `ACU` | Aurora Capacity Unit; a unit of Aurora Serverless compute capacity. |
| `ADR` | Architecture Decision Record; documents a decision and its trade-offs. |
| `AES-256` | Advanced Encryption Standard with a 256-bit key. |
| `ALB` | Application Load Balancer; no public application load balancer is planned. |
| `AL2023` | Amazon Linux 2023; the operating system image selected for EKS nodes. |
| `AMI` | Amazon Machine Image; the image used to launch an EC2 instance. |
| `API` | Application Programming Interface. |
| `APM` | Application Performance Monitoring. |
| `ARN` | Amazon Resource Name; a unique identifier for an AWS resource. |
| `AWS` | Amazon Web Services. |
| `AZ` | Availability Zone; an isolated location within an AWS Region. |
| `CD` | Continuous Delivery; the “CD” in the Argo CD product name. |
| `CI` | Continuous Integration; automatic build and verification of changes. |
| `CI/CD` | Continuous Integration and Continuous Delivery or Deployment. |
| `CLI` | Command-Line Interface; for example, the AWS CLI used by operators. |
| `CIDR` | Classless Inter-Domain Routing; notation for an IP network range. |
| `CMK` | Customer-Managed Key; an encryption key managed by the AWS account owner. |
| `CNI` | Container Network Interface; the plugin interface used for pod networking. |
| `CPU` | Central Processing Unit; a compute resource requested by workloads. |
| `CRD` | Custom Resource Definition; extends the Kubernetes API with a new resource kind. |
| `CSI` | Container Storage Interface; the standard interface for Kubernetes storage drivers. |
| `DB` | Database. |
| `DGS` | Domain Graph Service; the Netflix framework used to build GraphQL services. |
| `DLQ` | Dead-Letter Queue; holds messages that exhausted delivery attempts. |
| `DTO` | Data Transfer Object; a type used to carry data across an application boundary. |
| `E2E` | End-to-End; a test that exercises a complete user or system flow. |
| `EBS` | Amazon Elastic Block Store; persistent block storage for AWS compute resources. |
| `EBS CSI driver` | Kubernetes storage driver that provisions and attaches EBS volumes. |
| `EC2` | Amazon Elastic Compute Cloud; AWS virtual-machine compute service. |
| `ECR` | Amazon Elastic Container Registry; the project's private container image registry. |
| `ECS` | Amazon Elastic Container Service; an AWS container orchestration service. |
| `EKS` | Amazon Elastic Kubernetes Service; AWS's managed Kubernetes service. |
| `ELB` | Elastic Load Balancing; the AWS family that includes ALB and NLB. |
| `ENI` | Elastic Network Interface; a virtual network interface attached to an AWS resource. |
| `ESO` | External Secrets Operator; syncs external secret stores into Kubernetes Secrets. |
| `FX` | Foreign Exchange; conversion between currencies using an exchange rate. |
| `GB`, `GiB`, `MiB` | Gigabyte, gibibyte, and mebibyte; decimal and binary storage units. |
| `GID` | Group Identifier; the numeric Unix group identity used by a process or container. |
| `GraphQL` | Graph Query Language; the API query language served by Netflix DGS. |
| `HTTP` | Hypertext Transfer Protocol. |
| `HTTPS` | HTTP protected with Transport Layer Security. |
| `IAM` | Identity and Access Management; AWS identity and permission controls. |
| `IaC` | Infrastructure as Code; infrastructure defined and managed through code. |
| `ID` | Identifier. |
| `IP` | Internet Protocol. |
| `IPv4` | Internet Protocol version 4; the address format used by the EKS `/32` allowlist. |
| `ISO 4217` | Currency codes: BHD Bahraini dinar, EUR euro, GBP pound, JPY yen, PLN zloty, and USD US dollar. |
| `JDK` | Java Development Kit; tools for developing Java applications. |
| `JDBC` | Java Database Connectivity; the standard Java API for database connections. |
| `JaCoCo` | Java Code Coverage; the project's Java coverage measurement tool. |
| `JPA` | Jakarta Persistence API; the Java standard for object-relational persistence. |
| `JRE` | Java Runtime Environment. |
| `JSON` | JavaScript Object Notation; a text format for structured data. |
| `JVM` | Java Virtual Machine. |
| `JWT` | JSON Web Token; a token format whose signature does not encrypt its contents. |
| `K8s` | Common shorthand for Kubernetes. |
| `KMS` | AWS Key Management Service; manages encryption keys. |
| `NAT` | Network Address Translation; translates addresses between networks. |
| `NLB` | Network Load Balancer; an AWS load-balancing option not used by this lab. |
| `OIDC` | OpenID Connect; used by GitHub Actions to obtain short-lived AWS credentials. |
| `OLAP` | Online Analytical Processing; analytical queries over larger data sets. |
| `OLTP` | Online Transaction Processing; short operational database transactions. |
| `ORM` | Object-Relational Mapping; maps application objects to relational data. |
| `OSS` | Open-Source Software. |
| `OTel` | OpenTelemetry; vendor-neutral APIs and SDKs for telemetry. |
| `OTLP` | OpenTelemetry Protocol; transports telemetry to a collector or backend. |
| `PGDATA` | PostgreSQL environment variable that selects the database data directory. |
| `PR` | Pull Request. |
| `PV` | PersistentVolume; a Kubernetes storage resource backed by a volume. |
| `PVC` | PersistentVolumeClaim; a workload's request for persistent storage. |
| `RDS` | Amazon Relational Database Service; Aurora uses the RDS control plane. |
| `REST` | Representational State Transfer; an architectural style commonly used for HTTP APIs. |
| `RFC 1918` | The RFC defining private IPv4 address ranges. |
| `S3` | Amazon Simple Storage Service; the Terraform state bucket uses S3. |
| `SDL` | Schema Definition Language; the syntax used to define a GraphQL schema. |
| `SDK` | Software Development Kit. |
| `SHA-1` | Secure Hash Algorithm 1; Git commit IDs in this repository are 40 hex characters. |
| `SHA-256` | Secure Hash Algorithm with a 256-bit digest; used for image digests. |
| `SKU` | Stock Keeping Unit; identifies a product or product variant. |
| `SLO` | Service Level Objective; a measurable reliability target. |
| `SNS` | Amazon Simple Notification Service; managed pub/sub and notification delivery. |
| `SQL` | Structured Query Language; used with relational databases. |
| `SQS` | Amazon Simple Queue Service; AWS managed message queues. |
| `SSE` | Server-Side Encryption; encryption applied by the storage service. |
| `STS` | AWS Security Token Service; issues temporary AWS credentials. |
| `TLS` | Transport Layer Security; protects network communications. |
| `TF_VAR_` | Terraform environment-variable prefix for setting an input variable. |
| `UI` | User Interface. |
| `UID` | User Identifier. |
| `URI` | Uniform Resource Identifier. |
| `URL` | Uniform Resource Locator; a URI that identifies a network location. |
| `UUID` | Universally Unique Identifier. |
| `VAT` | Value-Added Tax. |
| `VPC` | Virtual Private Cloud; an isolated AWS network. |
| `YAML` | “YAML Ain't Markup Language”; a human-readable data serialization format. |

## Pricing and Migration

| Term | Plain-language explanation |
|---|---|
| Rounding contract | The selected rule rounds either each line item or the cart total; results can differ by a minor currency unit. |
| FX quote | A currency pair, rate, timestamp, and spread used by one calculation. |
| FX skew | A shadow difference explained by different rates or quote times, not by a pricing formula. |
| Characterization test | Records what the existing implementation does before changing its behavior. |
| Shadow mode | Legacy remains the served result while the new calculation runs asynchronously for comparison. |
| Price divergence | A measured difference between price results; any production gate needs a defined formula, denominator, sample, and owner. |
| Canary rollout | Routes a small, deterministic share of traffic to the new path before increasing exposure. |
| Strangler migration | Replaces a legacy boundary gradually while the remaining system continues to operate. |
| Migration bucket | The rollout unit; this lab uses product categories as examples, not as a confirmed client definition. |
| Kill switch | Forces routing back to legacy. The Spring adapter reads the shared value from PostgreSQL. |
| Audit snapshot | An immutable copy of calculation inputs and explanation used to inspect a price later. |
| Version-guarded upsert | Inserts or updates a record only when the incoming version is newer. |
| Line-item rounding | Rounds each order line before summing it; this can differ from cart-level rounding. |
| Minor unit | The smallest standard currency unit, such as one cent for EUR or USD. |
| `BigDecimal` vs `double` | `BigDecimal` supports decimal arithmetic; binary `double` can approximate values such as 0.1. |
| Gross price | A total that includes tax. Tax-inclusive extraction uses the gross amount, rate, and rate denominator. |
| Data dirtiness | Missing, invalid, stale, inconsistent, or out-of-range input data. |
| Rule version | A label identifying the rules used to calculate a price. |
| Idempotency key | Identifies a repeated request so it does not create duplicate work or side effects. |
| Full-jitter backoff | Retry delay selected randomly within an exponentially growing, capped window. |
| Transactional outbox | Stores workflow state and outbound intent in one database transaction; Phase 50 persists it, while publishing remains future work. |
| Payload fingerprint | SHA-256 digest of canonical workflow type, schema version, and JSON payload, used to detect idempotency conflicts. |
| Inbox idempotency | Records a stable event ID in the same transaction as workflow completion and its price result, preventing duplicate SQS delivery from repeating persistence. |
| SQS dead-letter queue | A separately configured queue that receives workflow messages after the source queue exhausts its redrive attempts; it is not the PostgreSQL outbox dead-letter state. |

## Java, APIs, and Quality

| Term | Plain-language explanation |
|---|---|
| `pricing-engine-service` | Stateless Spring Boot service for pricing and shadow comparison over internal REST/JSON. |
| `pricing-contracts` | Shared request and result records exchanged between persistence and engine services. |
| Spring Boot and `pricing-core` | Two Spring Boot deployables: persistence/orchestration and pricing engine. Only the engine packages `pricing-core` at runtime. |
| Spring Batch reconciliation | An offline job that compares candidate legacy and new totals. |
| Netflix DGS and GraphQL SDL | DGS serves the schema in `src/main/resources/schema/pricing.graphqls`; the SDL is the GraphQL contract. |
| Kafka and Avro contract | Kafka transports events; Avro schemas define their serialized shape and compatibility rules. |
| Envers and audit snapshot | Envers records JPA entity revisions; the immutable snapshot preserves the inputs for a price calculation. |
| Flyway migration | A numbered SQL file changes the database schema in a controlled order. |
| Testcontainers | Starts disposable PostgreSQL or Kafka dependencies for integration tests. |
| Karate | Describes REST contract tests with readable `.feature` scenarios. |
| HikariCP | JDBC connection pool; the transaction-boundary test verifies connections return to it. |
| Repeatable-read routing | Reads shared routing settings from one PostgreSQL transaction snapshot. |
| Checkstyle, Spotless, SpotBugs | Style rules, formatting, and static analysis of compiled Java code, respectively. |
| JaCoCo coverage gate | Measures line and branch execution; thresholds apply to selected `pricing-core`, `workflow-core`, and engine classes. |
| Micrometer Observation | Wraps `pricing.routing` so it can produce a timer metric and trace span. |
| Low-cardinality metric tag | A tag with a bounded set of values; do not tag per-order identifiers. |

## Delivery and Cloud

| Term | Plain-language explanation |
|---|---|
| GitHub Actions OIDC | The Terraform and image workflows exchange a short-lived GitHub identity token for AWS role credentials. |
| GitOps and Argo CD | Argo CD reconciles Kubernetes resources from Git. The dev Application auto-syncs; stage requires manual sync. Install Argo CD after EKS is ready. |
| Kustomize base and overlay | `k8s/base` holds shared resources; overlays exist for `local`, `dev`, and `stage`. |
| ConfigMap restart behavior | A ConfigMap carries non-secret settings; environment-variable changes need a pod rollout. |
| Kubernetes Secret reference | Manifests name secret keys without embedding passwords. |
| ExternalSecret / ClusterSecretStore | Requires ESO, Pod Identity, and remote secrets. |
| Terraform provider lock | `.terraform.lock.hcl` pins provider versions and checksums across local and CI runs. |
| Terraform state | Maps configuration to real resources and may contain sensitive values; keep it in the protected backend. |
| Aurora ACU and cost | The optional Aurora Serverless v2 module has a bounded capacity setting, but provisioned database resources can still incur charges. |
| EKS and storage readiness | The optional EKS foundation requires an approved Apply. Install EBS CSI before creating EBS-backed PVCs. |
| PostgreSQL persistence | The current Kubernetes sample uses ephemeral `emptyDir`; use a PVC before relying on data surviving pod replacement. |
