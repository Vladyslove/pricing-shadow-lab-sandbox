# Phase 43 — Quarkus and Spring Boot Engine Benchmark

## Scope

Added `pricing-engine-quarkus` as a local-only implementation of the existing
stateless pricing-engine HTTP contract. The Quarkus variant uses the same
`pricing-core` and `pricing-contracts` modules. It has no image-publishing,
Kubernetes, or Argo CD configuration.

## Repeatable benchmark

The standalone JDK 21 client is in `benchmarks/EngineHttpBenchmark.java`.
Start one runtime at a time on port 18081 with `-Xms64m -Xmx512m`; use Spring's
`--server.port=18081` or Quarkus's `-Dquarkus.http.port=18081`. Then run:

```powershell
New-Item -ItemType Directory -Force build\benchmark-classes | Out-Null
javac -d build\benchmark-classes benchmarks\EngineHttpBenchmark.java
java -cp build\benchmark-classes EngineHttpBenchmark `
  http://127.0.0.1:18081/internal/v1/prices 200 1000 8
```

The arguments are URL, warmup count, measured request count, and concurrency.
Startup-to-health and working-set measurements were collected separately.

## Tests-only commit

Commit `57d50486d22f338cfaeb77fcadf3bd2683c742c8`
(`test: define Quarkus pricing engine parity`):

- Expected red: all 5 Quarkus endpoint tests returned HTTP 404 because the
  resource implementation was not present; 49.97 seconds.

  ```powershell
  .\gradlew.bat :pricing-engine-quarkus:test --console=plain
  ```

- Formatting and test Checkstyle passed in 26.07 seconds:

  ```powershell
  .\gradlew.bat spotlessCheck checkstyleTest --console=plain
  ```

- The commit hook's Spotless/Checkstyle run passed; Gradle reported 1m10s.
- Quarkus 4.0.2.1 requires Gradle 9.6 or newer. The initial wrapper task
  attempt on Gradle 9.5.1 failed; the wrapper was updated to 9.9.0 before
  running the tests-only commit.

## Implementation commit

Implementation commit (this commit):
`feat: add local Quarkus engine benchmark variant`.

- Quarkus endpoint, health, metrics, and coverage checks passed in 57.23
  seconds:

  ```powershell
  .\gradlew.bat :pricing-engine-quarkus:check --console=plain
  ```

- All Java module checks and Quarkus packaging passed in 1m58.88s:

  ```powershell
  .\gradlew.bat :pricing-contracts:check :pricing-core:check `
    :workflow-core:check :pricing-engine-service:check `
    :pricing-engine-quarkus:check :pricing-engine-quarkus:quarkusBuild --console=plain
  ```

- The root architecture test passed in 20.14 seconds:

  ```powershell
  .\gradlew.bat :test --tests `
    com.lab.pricing.architecture.GitOpsPromotionManifestTest --console=plain
  ```

- Building the Spring Boot JAR and Quarkus fast-jar together passed in
  23.86 seconds.
- Local Gradle checks are the Java-test evidence for this phase; a GitHub
  dependency-submission result is not a Java test.
