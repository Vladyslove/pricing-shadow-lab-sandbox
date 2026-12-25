# ADR 0023: Extract a Stateless Pricing Engine Service

- Status: Accepted
- Date: 2026-12-25
- Supersedes: ADR 0011 for pricing execution

## Context

The Spring application combined persistence, API adapters, batch orchestration,
and a pure-Java pricing module. A Gradle library boundary alone does not provide
an independently deployable pricing service.

## Decision

- Run `pricing-core` inside a new stateless `pricing-engine-service`.
- Keep PostgreSQL, GraphQL, external REST, feature-flag routing, and batch
  orchestration in the existing persistence service.
- The persistence service applies bucket/canary/kill-switch routing and chooses
  the engine endpoint. Shadow mode serves the legacy result and returns the
  comparison diff without activating the new price.
- Exchange immutable requests and results through `pricing-contracts` over
  synchronous internal REST/JSON.
- Deploy both services into the existing EKS cluster with one replica per
  environment. The engine is an internal `ClusterIP` service with no database
  or persistent volume.
- Publish both images in the existing immutable ECR repository, using `sha-`
  tags for persistence and `engine-sha-` tags for the engine.

## Cost and Capacity

The current estimate is about $4.79/day for the EKS control plane, one
`c7i-flex.large` worker, and existing storage. One engine pod in each
environment adds 400m CPU and 512 MiB of resource requests. Node requests would
rise from 1100m/1732 MiB to about 1500m/2244 MiB. No worker, cluster, database,
or load balancer is planned, so the expected compute-cost increase is $0/day.
ECR storage for the second image is additional and depends on image size.

The node group is fixed at min/desired/max = 1, and the Kubernetes Metrics API
is unavailable. Requests fit on paper, but actual memory headroom has not been
measured. A second `c7i-flex.large` would add about $2.18/day, or
$15.25/week, if real usage requires it.

## Consequences

- Pricing can be deployed independently, but synchronous calls add network
  failure modes and latency.
- The persistence service uses 2-second connect and 3-second read timeouts and
  returns HTTP 502/503 when the engine fails.
- `pricing-contracts` is deliberately small, but both services share its
  version through the monorepo build.
- This split is a non-production learning exercise, not evidence of production
  traffic, independent teams, or scaling needs.
