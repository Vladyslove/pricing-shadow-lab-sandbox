# ADR 0026: Keep EKS for the Current Service Runtime

- Status: Proposed; awaiting user confirmation
- Date: 2026-12-26

## Context

The lab's current goal includes learning Kubernetes and Argo CD. EKS is
actively running the API, stateless pricing engine, and PostgreSQL in dev and
stage. The EKS cluster has one fixed `c7i-flex.large` worker. Services are
internal `ClusterIP` resources, so local access currently uses port-forward.
Actual traffic and pod-usage metrics are unavailable.

## Decision Proposal

- Retain EKS for the current lab and do not migrate the existing API or engine
  to Fargate, Lambda, or a standalone EC2 deployment.
- Treat ECS Fargate as a candidate only for a deliberate whole-topology
  comparison. Moving just the API and engine leaves PostgreSQL, the EKS node,
  and the EKS control plane in place.
- Treat Lambda as a candidate for future short-lived, asynchronous work after
  a durable queue/workflow exists, not as a direct replacement for the
  current long-running API and internal HTTP engine.
- Do not provision any alternative compute in this decision.

## Cost Inputs and Scenarios

The AWS Price List snapshot for `eu-north-1` on 2026-12-26 reports:

| Resource | On-demand rate | Illustrative monthly amount |
| --- | ---: | ---: |
| EKS standard control plane | $0.10/cluster-hour | $73.00 per 730-hour month |
| `c7i-flex.large` Linux EC2 | $0.09077/instance-hour | $66.26 per 730-hour month |
| ECS Fargate x86 Linux CPU | $0.0445/vCPU-hour | Depends on task size and runtime |
| ECS Fargate x86 Linux memory | $0.0049/GB-hour | Depends on task size and runtime |
| Lambda requests | $0.20/million | Depends on volume |
| Lambda duration | $0.0000166667/GB-second, first tier | Depends on memory and duration |

The EKS control plane plus one EC2 node is about $139.26/month for compute
alone. The broader ADR 0023 estimate is about $4.79/day after its included
storage estimate; it is not actual billed usage.

For a lower-bound ECS example, four always-on API/engine tasks (one of each
service in dev and stage) at 0.25 vCPU and 0.5 GB each cost about $39.64/month
for Fargate CPU and memory. This excludes network, logs, storage, and ingress.
If PostgreSQL stays in Kubernetes, that Fargate spend is additive to EKS rather
than a cluster replacement.

For scale only, 1M Lambda requests/month at 128 MiB and 50 ms each cost about
$0.30 for request and duration charges before API Gateway, logs, network, and
free-tier/credits. This is a hypothetical profile, not a prediction; current
request volume and duration are not measured.

## Operational and Data Constraints

- ECS Fargate can run long-lived containers but continues to bill for allocated
  CPU/memory while those tasks run. It removes EC2 worker management; it is not
  function-based Lambda.
- EKS Fargate retains the EKS control-plane charge. Current pod requests differ
  from their limits, but EKS Fargate requires them to match and adds 256 MiB
  per pod when determining the provisioned size.
- Dev/stage PostgreSQL uses EBS gp3 PVCs. EKS Fargate's persistent-storage
  path is static EFS; it cannot take the existing dynamic gp3 PVCs as-is.
- ECS tasks outside the cluster cannot use the current PostgreSQL `ClusterIP`
  directly. A private service/discovery and security-group design is required.
- A direct EC2 move might remove EKS control-plane fees, but it gives up
  Kubernetes/Argo examples and adds host patching, capacity, and recovery
  responsibilities.

## Consequences

- EKS remains the current platform; no resources or deployment manifests
  change.
- The full compute comparison remains workload-specific. Do not quote a
  Fargate or Lambda total without accounting for the database, networking,
  access path, and actual traffic profile.
- If a future workload is event-driven and short-lived, model Lambda with
  bounded concurrency, idempotency, and database connection behavior. If a
  container service needs independent scale without Kubernetes, compare ECS
  Fargate as a complete topology.
- No Terraform plan/apply or AWS changes were made for this review.

## References

- [Amazon EKS pricing](https://aws.amazon.com/eks/pricing/)
- [AWS Fargate pricing](https://aws.amazon.com/fargate/pricing/)
- [AWS Lambda pricing](https://aws.amazon.com/lambda/pricing/)
- [AWS EC2 pricing](https://aws.amazon.com/ec2/pricing/)
- [EKS Fargate pod configuration](https://docs.aws.amazon.com/eks/latest/userguide/fargate-pod-configuration.html)
- [ECS Fargate](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/AWS_Fargate.html)
- [ADR 0023: Stateless pricing engine](0023-pricing-engine-service.md)
- [ADR 0025: Kubernetes PostgreSQL](0025-keep-postgresql-for-current-lab.md)
