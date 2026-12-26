# ADR 0024: Keep Spring Boot After the Local Quarkus Engine Benchmark

- Status: Accepted for the current deployed services
- Date: 2026-12-26

## Context

The lab already runs two Spring Boot 4.2.1 services on Java 21. The stateless
pricing engine is isolated from persistence and orchestration, making it a
bounded target for a framework comparison. A full migration would also affect
the API service, GraphQL, Kafka, persistence, deployment, and operational
tooling, none of which were part of this experiment.

## Decision

- Keep Spring Boot as the deployed framework for both services.
- Retain `pricing-engine-quarkus` as a local benchmark variant only. Do not
  publish an image or add it to Kubernetes or Argo CD.
- Reconsider a migration only after a Linux/container-limited benchmark shows
  a repeatable benefit that changes capacity or cost, and compatibility,
  security, observability, and rollback are reviewed.

## Evidence

The comparison used the same Java 21.0.10 runtime, `-Xms64m -Xmx512m`, pricing
request, localhost endpoint, 200 warmup requests, 1,000 measured requests,
concurrency 8, and five runs per runtime. The measured request was
`POST /internal/v1/prices`; readiness was measured using Spring
`/actuator/health` and Quarkus `/q/health/ready`. No containers, CPU quotas,
native image, database, AWS resources, or external telemetry were involved.
Startup and working-set measurements below are single samples per runtime.

| Measure | Spring Boot 4.2.1 | Quarkus 4.0.2.1 |
| --- | ---: | ---: |
| Startup to healthy endpoint | 8.892 s | 3.883 s |
| Working set after readiness | 219.2 MiB | 139.1 MiB |
| Median throughput (five-run range) | 593.25 req/s (439.29–734.42) | 708.30 req/s (490.56–877.39) |
| Median p50 latency | 10.005 ms | 9.342 ms |
| Median p95 latency | 29.329 ms | 27.303 ms |
| Median p99 latency | 72.286 ms | 52.280 ms |

The Quarkus sample started faster and used a smaller initial working set.
Throughput and latency ranges overlap and varied between runs, so these local
results do not establish a production capacity or cost advantage. The Spring
Boot executable JAR was 23,876,728 bytes; the Quarkus fast-jar directory was
24,792,714 bytes. Those packaging formats are not directly comparable.

## Consequences

- Existing Spring Boot API/engine contracts, images, deployments, and rollback
  paths remain unchanged.
- The root Gradle wrapper is now 9.9.0 because the Quarkus Gradle plugin
  requires Gradle 9.6 or newer; existing Java modules were verified with the
  updated wrapper.
- The Quarkus module participates in Gradle checks but is not part of image
  publishing or GitOps deployment.
- No Aurora, Lambda, Fargate, or other AWS resources were created.
- If revisited, repeat on Linux containers with equal CPU/memory limits and
  controlled warm/cold runs; assess dependency security and operations before
  considering a deployed migration.
