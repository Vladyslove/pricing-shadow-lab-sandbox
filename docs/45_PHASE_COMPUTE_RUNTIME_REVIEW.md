# Phase 45 — Compute Runtime Trade Study

## Scope

Read-only comparison of current EKS with ECS Fargate, EKS Fargate, Lambda, and
direct EC2 for the existing workloads. No Terraform plan/apply, deployment
change, or AWS resource creation was performed.

## Current Workload

- EKS `eu-north-1`, Kubernetes 1.37, active; one `c7i-flex.large` node with
  min/desired/max = 1.
- Dev and stage each have one API pod, one pricing-engine pod, and one
  PostgreSQL pod. All six pods were `Running`, `1/1 Ready`, with zero restarts
  during the read-only check.
- The application and engine services are internal `ClusterIP`; there is no
  public application load balancer. Local access uses port-forward.
- The API/engine request 200m CPU and 256Mi memory each; PostgreSQL requests
  100m and 256Mi. Actual usage and traffic volume are not measured.
- PostgreSQL is kept in Kubernetes by the accepted ADR 0025. Its 5 GiB gp3
  PVCs mean a compute-only move cannot remove EKS without a separate data and
  storage design.

## Region-Specific Price Inputs

AWS Price List values queried on 2026-12-26 for `eu-north-1`:

| Item | Rate |
| --- | ---: |
| EKS standard control plane | $0.10/cluster-hour |
| `c7i-flex.large` Linux on-demand | $0.09077/instance-hour |
| ECS Fargate x86 Linux CPU | $0.0445/vCPU-hour |
| ECS Fargate x86 Linux memory | $0.0049/GB-hour |
| Lambda request charge | $0.20/million |
| Lambda x86 duration, first tier | $0.0000166667/GB-second |

Using 730 hours/month, EKS control plane plus the node is about $139.26/month
for compute alone. ADR 0023's broader estimate is about $4.79/day after
storage; it is not an AWS invoice.

Four always-on ECS Fargate tasks at the minimum 0.25 vCPU/0.5 GB size would be
about $39.64/month for CPU and memory. This represents one API and one engine
in each environment, excludes networking/logs/storage, and is not a full
replacement estimate. With PostgreSQL left in EKS, the EKS control plane and
worker remain, so those tasks add cost.

An illustrative 1M Lambda invocations/month at 128 MiB and 50 ms each cost
about $0.30 for requests and execution before API Gateway, logs, networking,
or credits. This does not predict the current API cost or fit.

## Findings

- **EKS:** Best fit for the current learning goal and existing Argo CD workflow.
  The fixed cluster/node cost continues while the lab is running.
- **ECS Fargate:** Removes EC2 worker management and the EKS control plane if
  the whole topology leaves Kubernetes. Moving only API/engine while
  PostgreSQL stays in EKS is not a cost-saving replacement and needs a new
  private connection path to PostgreSQL.
- **EKS Fargate:** Does not remove the EKS control-plane charge. Current pod
  requests and limits differ, while EKS Fargate requires them to match; it
  adds 256 MiB per pod and rounds resource sizes. The current Postgres EBS
  gp3 PVC is not a drop-in fit; EKS Fargate supports static EFS, not dynamic
  persistent-volume provisioning.
- **Lambda:** Fits short, bounded, event-driven tasks when traffic is sparse
  or bursty. It is not a drop-in for the current long-running synchronous API
  and engine; cold starts, invocation limits, DB connections, retries, and
  an API/event front door must be measured.
- **Direct EC2:** The current instance's compute rate is about $66.26/month.
  Removing EKS could reduce platform fees, but host patching, capacity,
  recovery, and loss of the Kubernetes/Argo learning path are trade-offs.

## Recommendation

Retain EKS for the current lab. Consider Lambda for a future bounded
asynchronous worker after a durable queue/workflow exists; compare ECS Fargate
only as a complete topology that includes PostgreSQL, network access, and
service discovery. ADR 0026 records this as a proposed decision pending user
confirmation.
