# Verification Log

This log records commands and measured durations for the curated milestone
history. The public history was assembled from a sanitized project snapshot;
its commit dates are the dates of reconstruction, not original development
dates.

## Stage A — Pricing Core

### Tests-first commit

- Commit: `e41997f Stage A1: define pricing-core behavior with tests`
- Command: `.\gradlew.bat --no-daemon :pricing-core:test`
- Expected red: **FAILED**, test compilation reports missing pricing-core
  production types while those sources were temporarily withheld.
- Measured duration: **28.957s**.
- `.\gradlew.bat --no-daemon :pricing-core:spotlessCheck :pricing-core:checkstyleTest`
  — **BUILD SUCCESSFUL**, **42.335s**.
- Formatter and test Checkstyle passed; SpotBugs/JaCoCo not run in this
  tests-only commit.

### Implementation commit

- Commit: pending hash, `Stage A2: implement pure pricing core`.
- Added the pure-Java domain, pricing, migration, FX, shadow classes, and the CLI
  example. Updated ADRs 0002–0004 from proposed test contracts to accepted
  decisions.
- Full attempt: `.\gradlew.bat --no-daemon clean check --profile` —
  **FAILED, 5m 42.286s**. Root Testcontainers initialization could not connect
  to the local Docker API (`NoHttpResponseException`); 16 root tests completed,
  one container-backed initialization failed.
- Passing local verification:
  `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 1m 47.879s**. Root tests were excluded because local
  Docker is unavailable; `pricing-core:test` and its coverage gate ran.
- `pricing-core:test`: **passed, 13.221s** in the successful profiled check.
- `pricing-core:jacocoTestCoverageVerification`: **passed, 19.400s**.
- Gradle profile task durations:

| Check (Gradle task) | Root | `pricing-core` |
|---|---:|---:|
| `test` | excluded | 13.221s |
| `checkstyleMain` | 0.190s (UP-TO-DATE) | 14.841s |
| `checkstyleTest` | 0.023s (UP-TO-DATE) | 58.158s |
| `spotbugsMain` | 0.158s (UP-TO-DATE) | 45.238s |
| `spotbugsTest` | 0.058s (UP-TO-DATE) | 44.977s |
| `spotlessJava` | 0.990s (UP-TO-DATE) | 8.456s |
| `spotlessJavaCheck` | 0.033s (UP-TO-DATE) | 0.006s |
| `jacocoTestReport` | not run (root tests excluded) | 6.668s |
| `jacocoTestCoverageVerification` | not configured for root | 19.400s |
- CI is local-only so far; no remote is configured.

## Stage B1 — Persistence and Audit Tests

### Tests-first commit

- Commit: pending hash, `Stage B1: define persistence and audit behavior`.
- Tests: serializer contract and PostgreSQL persistence/audit integration.
- Command:
  `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.persistence.AuditSnapshotSerializerTest --tests com.lab.pricing.persistence.PricingPersistenceIntegrationTest`
- Expected red: **FAILED**, compilation cannot resolve persistence entities,
  repositories, application, and service while adapter implementation is absent.
- Measured duration: **41.959s**.
- `.\gradlew.bat --no-daemon spotlessApply`: **success, 25s**.
- `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **BUILD SUCCESSFUL, 1m 12.399s**.
- SpotBugs and JaCoCo: not run for this tests-only commit.

## Stage B1 — Persistence and Audit Tests

### Tests-first commit

- Commit: pending hash, `Stage B1: define persistence and audit behavior`
- Command: `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.persistence.AuditSnapshotSerializerTest --tests com.lab.pricing.persistence.PricingPersistenceIntegrationTest`
- Result and duration: pending red run before adapter implementation.
- Test Checkstyle/Spotless: pending.
