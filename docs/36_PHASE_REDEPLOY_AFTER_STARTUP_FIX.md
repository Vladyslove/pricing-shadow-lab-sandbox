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

- Commit: this implementation commit,
  `chore: retag persistence and engine images after startup fix`.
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

- GitHub check and Argo rollout: pending.

## Rollout

Dev auto-syncs. Do not sync stage until both dev services are Ready, the
persistence endpoint successfully calls the engine and stores its result, and
both readiness endpoints return `UP`. Then manually sync stage and verify the
same conditions. No additional AWS resources are planned.
