# Phase 34 — Promote Pricing Engine to Dev and Stage

## Published Images

Main commit `1c7d79511318fbf3d29af22a59335ec90836c0e9` published both service
images in workflow run `51857310728`, which passed in 2m1s.

- Persistence: `sha-1c7d79511318fbf3d29af22a59335ec90836c0e9`.
- Engine: `engine-sha-1c7d79511318fbf3d29af22a59335ec90836c0e9`.
- The verified ECR digests and sizes are recorded in
  `docs/33_PHASE_PRICING_ENGINE_SERVICE.md`.

## Tests-only Commit

- Commit `c03401293e18efebc096a2db632c8631c99c9fcf`:
  `test: promote pricing engine to dev and stage`.
- The GitOps promotion contract failed as expected before overlay updates:
  2 tests failed because the new engine resources and immutable tags were not
  yet in dev/stage. Result: **expected red**, 30.68 s.

  ```powershell
  $test = 'com.lab.pricing.architecture.GitOpsPromotionManifestTest'
  .\gradlew.bat :test --tests $test --rerun-tasks --console=plain
  ```

- Pre-commit Spotless and Checkstyle passed in 50 s:

  ```sh
  sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest
  ```

## Implementation Commit

- Commit `81bc8a84d02108629af6354025c7df386aeff570`:
  `chore: promote pricing engine to dev and stage`.
- Dev and stage overlays use the main commit's immutable root and engine tags
  and include the internal `pricing-engine` ClusterIP workload.
- Focused GitOps test passed in 39.63 s:

  ```powershell
  $test = 'com.lab.pricing.architecture.GitOpsPromotionManifestTest'
  .\gradlew.bat :test --tests $test --rerun-tasks --console=plain
  ```

- `kubectl kustomize k8s/overlays/dev` passed in 0.66 s and
  `kubectl kustomize k8s/overlays/stage` passed in 0.65 s.
- Spotless and Checkstyle passed in 31.34 s:

  ```powershell
  .\gradlew.bat --no-daemon spotlessCheck checkstyleMain checkstyleTest --console=plain
  ```

- PR #33 merged as `c63c470346c8f52d8ea8ebf2c5f5f2f53f101aff`; its
  `submit-gradle` dependency-submission check passed in 53 s, but did not run
  the Java test suite.
- The first dev sync installed the engine, but the persistence image failed at
  startup because its RestClient builder bean was unavailable. PR #34 fixed
  startup; PR #35 promoted the replacement image.

## Final Rollout

PR #35 merged as `565253b4378a97fca460f33eeaa9dc917840d1d9`. Dev auto-synced;
stage was manually synced only after dev became Healthy. Both services are
healthy in both namespaces, with no public load balancer or added worker.
