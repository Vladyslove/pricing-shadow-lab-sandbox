# Phase 36 — Re-promote the RestClient Startup Fix

## Hotfix Images

Main commit `46ee58523e349420e0a523bff264340945440832` published the fixed
persistence and engine images in workflow `51861962408`, which passed in 2m3s.

- Persistence tag: `sha-46ee58523e349420e0a523bff264340945440832`.
- Engine tag: `engine-sha-46ee58523e349420e0a523bff264340945440832`.
- Verified ECR digests and sizes are recorded in Phase 35.

## Tests-only Commit

- Commit `e6d0851e3b7ef0b5b30b1175fd5ab1599cad96bf`:
  `test: promote hotfixed persistence image`.
- The promotion test failed as expected because dev/stage still referenced
  the prior SHA tags. Result: **expected red**, 36.28 s.

  ```powershell
  $test = 'com.lab.pricing.architecture.GitOpsPromotionManifestTest'
  .\gradlew.bat :test --tests $test --rerun-tasks --console=plain
  ```

- Pre-commit Spotless and Checkstyle passed in 52 s.

## Implementation Commit

- Commit `0815e092469a463f1603fdc5e4f560c0d9ed3e29`:
  `chore: retag services after RestClient startup fix`.
- Updated dev and stage to the verified fixed image tags and retained the
  internal engine ClusterIP workload.
- Focused GitOps promotion test passed in 31.26 s:

  ```powershell
  $test = 'com.lab.pricing.architecture.GitOpsPromotionManifestTest'
  .\gradlew.bat :test --tests $test --rerun-tasks --console=plain
  ```

- `kubectl kustomize k8s/overlays/dev` passed in 0.56 s;
  `kubectl kustomize k8s/overlays/stage` passed in 0.62 s.
- Spotless and Checkstyle passed in 45.78 s:

  ```powershell
  .\gradlew.bat --no-daemon spotlessCheck checkstyleMain checkstyleTest --console=plain
  ```

- PR #35 merged as `565253b4378a97fca460f33eeaa9dc917840d1d9`. Its
  `submit-gradle` dependency-submission check passed in 50 s; it did not run
  Java tests.

## Final Rollout

Dev auto-synced at revision `565253b4378a97fca460f33eeaa9dc917840d1d9`.
After dev was healthy, stage was explicitly synced through the Argo
Application's `operation.sync` at the same revision. The cluster, dev, and
stage Argo Applications are all `Synced` and `Healthy`.

Each environment has one Ready persistence pod, one Ready pricing-engine pod,
and one Ready PostgreSQL pod. Both database PVCs are 5 GiB `gp3` and `Bound`.
Both services use internal `ClusterIP` addresses; no public load balancer or
additional worker was created.

The dev smoke request returned HTTP 201, `47.48 EUR`, route `SHADOW/LEGACY`,
and `MATCH`; the selected legacy result was persisted. The stage smoke request
returned HTTP 201, `47.48 EUR`, route `CANARY/LEGACY`, and persisted its
selected legacy result. In both environments,
`/actuator/health/readiness` returned `UP` through local port-forwards.

The single node now has 1500m CPU requests (77%) and 2244 MiB memory requests
(71%); it is Ready without memory or disk pressure. The Kubernetes Metrics API
is unavailable, so actual memory headroom remains unmeasured.

Non-blocking observability issue: both app pods still log failed OTLP exports
to `localhost:4318` despite `OTEL_TRACING_ENABLED=false`. It does not affect
readiness and was not changed in this phase.
