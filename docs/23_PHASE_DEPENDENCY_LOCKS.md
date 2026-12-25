# Phase 23 - Gradle Dependency Locks

## Tests-only commit

- Commit: `fe640bb test: guard Gradle dependency lock security`.
- Command: `.\gradlew test --tests
  com.lab.pricing.architecture.GradleDependencyLockSecurityTest --console=plain`.
- Expected red: **FAILED** because the lockfile contained known vulnerable versions.
- Measured duration: **25.5 s**.
- Pre-commit hook:
  `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest` -
  **BUILD SUCCESSFUL, 1m 22s**.
- JaCoCo report ran as a test finalizer. SpotBugs and coverage verification were
  not run in this tests-only commit.

## Implementation commit

- Commit: `91abb7e fix: lock patched Gradle dependency versions`.
- Added the root `gradle.lockfile` with patched versions for the reported alerts.
- `.\gradlew dependencies --console=plain` -
  **BUILD SUCCESSFUL, 65.4 s**. The lockfile resolves the patched versions without
  a global `resolutionStrategy.force`.
- `.\gradlew :test --tests
  com.lab.pricing.architecture.GradleDependencyLockSecurityTest --rerun-tasks
  --console=plain` - **BUILD SUCCESSFUL, 47.3 s**.
- `.\gradlew check --console=plain` - **FAILED, 185.6 s**: 37 tests completed,
  2 failed and 11 were skipped. The failures are missing-path errors in the
  unchanged `KubernetesDeploymentManifestTest`: it expects
  `k8s/base/pricing-shadow-lab-deployment.yaml` and `k8s/base/config-map.yaml`,
  while tracked files are under `k8s/base/application/`.
- Spotless, Checkstyle and SpotBugs passed during `check`; JaCoCo report was
  generated. Root coverage verification is not configured.
- PR #16 merged as `449395d`. Post-merge Automatic Dependency Submission
  run `51758586370` passed; six Snappy/LZ4 alerts were fixed, with seven
  alerts remaining.
- Image publish run `51758587216` first failed because the
  `AWS_ECR_PUSH_ROLE_ARN` repository variable was missing. After configuring it,
  the retry reached ECR but failed on the manifest request with HTTP 403.
  The least-privilege policy follow-up is documented in Phase 24.
