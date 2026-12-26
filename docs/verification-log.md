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

- Commit: `cc2f738 Stage A2: implement pure pricing core`.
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

## Stage B — Persistence and Audit

### Tests-first commit

- `2acb27b Stage B1: define persistence and audit behavior with tests`
- Tests: serializer contract and PostgreSQL persistence/audit integration.
- Command:
  `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.persistence.AuditSnapshotSerializerTest --tests com.lab.pricing.persistence.PricingPersistenceIntegrationTest`
- Expected red: **FAILED**, compilation could not resolve persistence entities,
  repositories, application, and service while adapter implementation was
  withheld. Later root adapter tests also reported unresolved references.
- Measured duration: **1m 03.822s**.
- `.\gradlew.bat --no-daemon spotlessApply`: **success, 26.267s**.
- `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **BUILD SUCCESSFUL, 1m 07.630s**.
- SpotBugs and JaCoCo: not run for this tests-only commit.

### Implementation commit

- Commit: `61c4de1 Stage B2: add PostgreSQL persistence and audit`.
- Added JPA entities/repositories, Flyway V1/V2, mapper/serializer, persistence
  service, and the Spring Boot persistence application.
- Targeted command:
  `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.persistence.AuditSnapshotSerializerTest --tests com.lab.pricing.persistence.PricingPersistenceIntegrationTest`
  — **BUILD SUCCESSFUL, 2m 11.870s**.
- Full available gates:
  `.\gradlew.bat --no-daemon clean check -x :test --profile` —
  **BUILD SUCCESSFUL, 2m 50.747s**. Root integration tests are excluded in this
  command; pricing-core tests and its JaCoCo gate run.
- Profile task durations:

| Check (Gradle task) | Root | `pricing-core` |
|---|---:|---:|
| `test` | excluded | 15.855s |
| `checkstyleMain` | 30.340s | 27.759s |
| `checkstyleTest` | 42.381s | 15.041s |
| `spotbugsMain` | 49.358s | 45.978s |
| `spotbugsTest` | 51.573s | 44.605s |
| `spotlessJava` | 23.998s | 1.560s |
| `spotlessJavaCheck` | 0.011s | 0.005s |
| `jacocoTestReport` | not run (root tests excluded) | 2.965s |
| `jacocoTestCoverageVerification` | not configured for root | 3.753s |
- JaCoCo core line/branch gate: **passed**.
- CI is local-only; this reconstructed public repo has no remote configured.

## Stage B3 — REST/GraphQL API Tests

### Tests-first commit

- Commit: `864f05a Stage B3: define REST and GraphQL API behavior with tests`.
- Tests: REST/GraphQL response contract, Karate HTTP contract, and transaction
  boundary checks.
- Command:
  `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.persistence.PricingApiIntegrationTest --tests com.lab.pricing.persistence.KaratePriceApiContractTest --tests com.lab.pricing.persistence.HikariTransactionBoundaryTest`
- Expected red: **FAILED** during `compileTestJava` because the API query service,
  REST controller, and GraphQL data fetcher were withheld. The compiler also
  reported dependent references from the later OpenAPI test in the working
  tree; that test is not part of this milestone.
- Measured duration: **36.304s**.
- `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **BUILD SUCCESSFUL, 42.915s**.
- SpotBugs and JaCoCo: not run for this tests-only commit.

### Implementation commit

- Commit: `b06ac0d Stage B3: expose pricing calculations through REST and GraphQL`.
- Added REST and DGS query adapters, GraphQL SDL, and Karate REST/GraphQL
  contract scenarios. Updated ADR 0006 to accepted.
- Targeted command:
  `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.persistence.PricingApiIntegrationTest --tests com.lab.pricing.persistence.KaratePriceApiContractTest --tests com.lab.pricing.persistence.HikariTransactionBoundaryTest`
  — **BUILD SUCCESSFUL, 37.214s**. Results: one transaction-boundary test
  passed; the REST/GraphQL and Karate integration tests were skipped because
  Testcontainers could not find Docker. The root JaCoCo report ran as the test
  finalizer; a root coverage-verification gate is not configured. Endpoint
  runtime behavior therefore remains unverified in this environment.
- Quality command:
  `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 29.350s**. Root Checkstyle, SpotBugs, and Spotless tasks
  completed successfully (UP-TO-DATE); pricing-core tests and its JaCoCo
  coverage gate also completed successfully (UP-TO-DATE). Root tests were
  excluded here; the focused API tests ran separately, with the two
  Docker-backed integration tests skipped as noted above.
- CI was not run; this reconstructed repository has no remote configured.

### Test-fixture follow-up

- Commit: `14a9a75 Stage B3: include Karate test property configuration`.
- Added `karate-config.js`, which maps the test runner's system properties to
  the feature variables used by the Karate contract.
- Re-run command:
  `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.persistence.PricingApiIntegrationTest --tests com.lab.pricing.persistence.KaratePriceApiContractTest --tests com.lab.pricing.persistence.HikariTransactionBoundaryTest`
  — **BUILD SUCCESSFUL, 30.331s**, all tasks UP-TO-DATE; Gradle did not rerun
  the tests. The two Docker-backed contract tests remain skipped, so Karate
  execution with the committed configuration is not verified here.

## Stage B4 — Kafka and Avro

### Tests-first commit

- Commit: `d653ff5 Stage B4: define Kafka and Avro behavior with tests`.
- Tests: Avro decimal-safe round trip and validation; version-guarded database
  upserts; duplicate/out-of-order handling through the Kafka listener.
- Expected-red command:
  `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.events.PriceUpdateAvroCodecTest --tests com.lab.pricing.events.PriceUpdateIntegrationTest`
  — **FAILED, 47.163s**. With B4 production sources withheld, test compilation
  reported unresolved event types, as expected.
- The same command with implementation sources present:
  **BUILD SUCCESSFUL, 50.370s**; three codec tests passed and the two
  Docker-backed integration tests were skipped. The root JaCoCo report ran as
  the test finalizer.
- `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **BUILD SUCCESSFUL, 36.299s**.
- SpotBugs and the root coverage gate were not run for this tests-only commit.

### Implementation commit

- Commit: `28b262a Stage B4: implement versioned Kafka price updates with Avro`.
- Added the Avro event schema/codec, validated event model, Kafka listener and
  configuration, and a database upsert that ignores duplicate or stale
  versions. Kafka ingestion is off by default and can be configured by
  environment. The existing V2 migration already supplies the required
  `product_price` columns; no migration was needed. ADR 0007 is accepted.
- Targeted command:
  `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.events.PriceUpdateAvroCodecTest --tests com.lab.pricing.events.PriceUpdateIntegrationTest`
  — **BUILD SUCCESSFUL, 38.171s**; three codec tests passed and both
  Docker-backed integration tests were skipped because Testcontainers could
  not find Docker. The root JaCoCo report ran; a root coverage-verification
  gate is not configured.
- Quality command:
  `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 1m 17.088s**. Root Checkstyle and SpotBugs tasks passed;
  Spotless passed (UP-TO-DATE). Pricing-core tests and its JaCoCo coverage gate
  passed (UP-TO-DATE). Root tests were excluded because the focused B4 tests
  ran separately.
- CI was not run; this reconstructed repository has no remote configured.

## Stage B5 — MapStruct and Batch Reconciliation

### Tests-first commit

- Commit: `a5fcc8a Stage B5: define reconciliation batch behavior with tests`.
- Tests: MapStruct source/target currency mapping, processor classification and
  anomaly validation, bucket-scoped job results, idempotent reruns, and restart
  after correcting invalid candidate data.
- Initial integration-only probes were not red tests:
  `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.batch.PriceReconciliationBatchIntegrationTest`
  — **BUILD SUCCESSFUL, 40.905s**, two tests skipped; the clean rerun
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.batch.PriceReconciliationBatchIntegrationTest`
  — **BUILD SUCCESSFUL, 53.028s**, also two tests skipped. Added direct
  processor tests so the tests-first check has a real compile-time failure
  without B5 implementation.
- Expected-red command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.batch.PriceReconciliationProcessorTest --tests com.lab.pricing.batch.PriceReconciliationBatchIntegrationTest --tests com.lab.pricing.persistence.PriceCalculationMapperTest`
  — **FAILED, 46.997s**; eight unresolved B5 production references during test
  compilation.
- First `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **FAILED, 32.433s** because the new processor test needed repository
  formatting. `.\gradlew.bat --no-daemon spotlessApply` — **BUILD SUCCESSFUL,
  24s** (Gradle-reported). Final `spotlessCheck checkstyleTest`:
  **BUILD SUCCESSFUL, 48.103s**.
- SpotBugs and root JaCoCo coverage verification were not run for this
  tests-only commit.

### Implementation commit

- Commit: `ac92ff1 Stage B5: implement MapStruct-backed reconciliation batch`.
- Added the Spring Batch candidate reader, processor, idempotent writer, job,
  and Flyway V3 schema. Disabled automatic job execution on application startup;
  jobs are launched explicitly with bucket and run parameters. ADR 0008 is
  accepted.
- Targeted command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.batch.PriceReconciliationProcessorTest --tests com.lab.pricing.batch.PriceReconciliationBatchIntegrationTest --tests com.lab.pricing.persistence.PriceCalculationMapperTest`
  — **BUILD SUCCESSFUL, 52.021s**; both processor tests and the mapper test
  passed. The two PostgreSQL integration tests were skipped because
  Testcontainers could not find Docker. The root JaCoCo report ran; a root
  coverage-verification gate is not configured.
- Quality command:
  `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 2m 30.120s**. Root Checkstyle, SpotBugs, and Spotless
  passed; pricing-core tests and its JaCoCo coverage gate passed. Root tests
  were excluded because the focused B5 tests ran separately.
- CI was not run; this reconstructed repository has no remote configured.

## Stage C1 — GitLab CI

### Configuration commit

- Commit: `4c918b3 Stage C1: add GitLab CI quality and package pipeline`.
- Added a Gradle verification job with JUnit/JaCoCo artifacts and a
  Docker-in-Docker package job. The package job is gated on `Dockerfile`, which
  is introduced in a later roadmap stage.
- `jshell --class-path "$jar" --feedback concise` (SnakeYAML 2.5; parsed
  `.gitlab-ci.yml` and asserted the `verify`/`package` stages and Dockerfile
  gate) — **passed, 6.308s**.
- GitLab CI Lint and a remote pipeline were not run; the configured remote is
  GitHub, which does not execute `.gitlab-ci.yml`. No GitLab remote is set.
- GitHub Automatic Dependency Submission run `50917490187` failed with
  `./gradlew: Permission denied`; the wrapper was tracked as mode `100644`.
  After tracking `gradlew` as executable, run `50918500232` completed
  **successfully in 54s**.

## Podman Integration Test Follow-up

- The Docker-compatible Podman named pipe responded to `/_ping` with HTTP 200.
  Integration runs used `DOCKER_HOST=npipe:////./pipe/docker_engine`.
- The first run with future uncommitted ADR 0012 source files in the classpath
  failed all seven contexts because `DatabaseBackedPricingRouter` required a
  missing `PricingMigrationRouter` bean (**2m 46.047s**). Those future files
  were temporarily removed from the test classpath and restored unchanged.
- The first isolated run after the Kafka polling fix had six passing tests and
  one Karate failure because the GraphQL query was evaluated as JavaScript
  (**3m 23.205s**).
  Changed the Karate step to a raw-text query and verified it separately:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.persistence.KaratePriceApiContractTest`
  — **BUILD SUCCESSFUL, 2m 49.041s**.
- Final isolated integration command:
  `$env:DOCKER_HOST='npipe:////./pipe/docker_engine'; .\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.persistence.PricingPersistenceIntegrationTest --tests com.lab.pricing.persistence.PricingApiIntegrationTest --tests com.lab.pricing.persistence.KaratePriceApiContractTest --tests com.lab.pricing.events.PriceUpdateIntegrationTest --tests com.lab.pricing.batch.PriceReconciliationBatchIntegrationTest`
  — **BUILD SUCCESSFUL, 3m 14.418s**. All seven tests passed; none were
  skipped.
- `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **BUILD SUCCESSFUL, 1m 11.925s** after the two test corrections.
- Test fixes were committed as `1ac8cdf Fix Karate and Kafka integration test assertions`.

## Local Git Hook Setup

- Added `.githooks/pre-commit` to run
  `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`.
- Configured this clone with
  `git config --local core.hooksPath .githooks`; this setting is not committed.
- `git hook run pre-commit`: **BUILD SUCCESSFUL, 1m 20.910s**. Spotless and
  main/test Checkstyle passed.

## Stage C2 — OpenAPI

### Tests-first commit

- Commit: `bcdda71 Stage C2: define OpenAPI contract with tests`.
- Test: generated API document includes the lookup operation ID, UUID path
  parameter, 200/404 responses, and `PriceCalculationView` schema.
- Expected-red command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.persistence.PriceCalculationOpenApiContractTest`
  — **FAILED, 1m 56.069s** because Springdoc generated operation ID `find`
  instead of the contract's `findPriceCalculation`.
- `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **BUILD SUCCESSFUL, 53.392s**.
- SpotBugs and root JaCoCo coverage verification were not run for this
  tests-only commit.

### Implementation commit

- Commit: `0da80fa Stage C2: publish OpenAPI for price calculation lookup`.
- Added an explicit operation ID, response descriptions, and the 200 response
  schema; ADR 0010 is accepted. Springdoc is present in the committed Gradle
  baseline, and the generated `/v3/api-docs` endpoint is retained.
- `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.persistence.PriceCalculationOpenApiContractTest`
  — **BUILD SUCCESSFUL, 1m 27.095s**; one test passed, none skipped. The root
  JaCoCo report ran; a root coverage-verification gate is not configured.
- The first `.\gradlew.bat --no-daemon check -x :test --profile`:
  **FAILED, 1m 27.845s** because the new annotation needed repository
  formatting. `.\gradlew.bat --no-daemon spo'tlessApply`:
  **BUILD SUCCESSFUL, 27.790s**. Final
  `.\gradlew.bat --no-daemon check -x :test --profile`:
  **BUILD SUCCESSFUL, 2m 9.854s**. Checkstyle, SpotBugs, Spotless, pricing-core
  tests, and its JaCoCo coverage gate passed; root tests were excluded because
  the focused OpenAPI test ran separately.

## Stage C3 — Modular Pricing Core

### Architecture guard commit

- Commit: `34f6934 Stage C3: enforce pure pricing-core boundaries`.
- Added an ArchUnit test for the explicit core package set, no dependencies on
  Spring/JPA or adapter packages, and acyclic core package slices. The module
  already existed, so no production source move was needed; ADR 0011 now states
  the enforced boundaries.
- `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.architecture.PricingCoreModuleBoundaryTest`
  — **BUILD SUCCESSFUL, 51.683s**; one test passed. The root JaCoCo report ran;
  root coverage verification was not configured for this test.
- `git hook run pre-commit`: **BUILD SUCCESSFUL, 31.861s**. Spotless and
  main/test Checkstyle passed (UP-TO-DATE).

## Dependency Alert Remediation

- The screenshot listed critical Tomcat, Spring Web MVC, Netty, and
  HttpComponents alerts. Boot 3.5.15 and 3.5.16 both resolved Spring 6.2.19,
  Tomcat 10.1.55, Netty 4.1.135.Final, and HttpClient 5.5.2 in the BOM.
- Upgraded the Spring Boot plugin and BOM to 4.2.1, DGS to 12.2.0, and
  Springdoc to 3.3.0. Added Boot 4 Kafka, Flyway, and MVC-test starters and
  migrated the code to Jackson 3 and Spring Batch 6 APIs.
- The Boot 4.2.1 BOM resolves Spring 7.1.1, Tomcat 11.0.30, Netty 4.2.22.Final,
  and manages HttpClient 5.6.5. The local runtime/test graphs do not currently
  include HttpClient 5.
- `.\gradlew.bat --no-daemon :compileTestJava`:
  **BUILD SUCCESSFUL, 46.328s** after the Batch 6 and Boot 4 test-package
  migrations.
- `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.persistence.AuditSnapshotSerializerTest --tests com.lab.pricing.persistence.PriceCalculationOpenApiContractTest`
  — **BUILD SUCCESSFUL, 1m 41.895s**, two tests passed.
- `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.batch.PriceReconciliationProcessorTest --tests com.lab.pricing.batch.PriceReconciliationBatchIntegrationTest`
  — **BUILD SUCCESSFUL, 2m 7.717s**, four tests passed against Podman.
- The selected 17-test run had one transient Podman `NoHttpResponse` while
  starting PostgreSQL (**3m 37.432s**); the other 16 tests passed. Retrying
  `PricingApiIntegrationTest` alone succeeded (**2m 31.015s**).
- Final local quality gates:
  `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 2m 27.437s**. Spotless, Checkstyle, SpotBugs, pricing-core
  tests, and its JaCoCo coverage gate passed. Root tests were excluded because
  focused tests ran separately.
- `git hook run pre-commit`: **BUILD SUCCESSFUL, 30.389s**. Spotless and
  main/test Checkstyle passed (UP-TO-DATE).
- After dependency submission, the GitHub push warning dropped from 89 alerts
  (10 critical, 36 high, 41 moderate, 2 low) to 13 (0 critical, 8 high,
  4 moderate, 1 low). The alert list itself still needs review.
- GitHub Automatic Dependency Submission run `50940635800` completed
  **successfully** and submitted the Boot 4.2.1 dependency graph.

## Stage C4 — PostgreSQL Runtime Pricing Flags

### Tests-first commit

- Commit: `0507f00 Stage C4: define PostgreSQL runtime routing behavior`.
- Extended the PostgreSQL integration contract to verify independent bucket
  configurations and that the routing endpoint does not accept unauthenticated
  writes.
- Expected-red command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.persistence.PricingRuntimeFlagsIntegrationTest`
  — **FAILED, 3m 17.415s** while V4 schema and routing adapters were withheld:
  two tests failed on absent routing tables; the write-method contract failed
  because the route endpoint was not present.
- First `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **FAILED, 51.140s** because the added POST assertion needed repository
  formatting. `.\gradlew.bat --no-daemon spotlessApply`:
  **BUILD SUCCESSFUL, 26s** (Gradle-reported). Final
  `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **BUILD SUCCESSFUL, 1m 29.064s**.
- SpotBugs and root JaCoCo coverage verification were not run for this
  tests-only commit.

### Implementation commit

- Commit: `ae86aaa Stage C4: add shared PostgreSQL routing and kill switch`.
- Added the runtime configuration JPA entities/repositories, repeatable-read
  database router, read-only REST endpoint, routing-policy bean, and Flyway V4
  schema with safe legacy defaults. ADR 0012 is accepted.
- `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.persistence.PricingRuntimeFlagsIntegrationTest`
  — **BUILD SUCCESSFUL, 2m 45.978s**; all three tests passed against Podman
  PostgreSQL, none skipped. The root JaCoCo report ran; root coverage
  verification is not configured.
- `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 3m 19.650s**. Root Checkstyle, SpotBugs, and Spotless
  passed; pricing-core tests and its JaCoCo coverage gate passed. Root tests
  were excluded because the targeted Podman integration test ran separately.
- CI and remote checks are pending the implementation push.

## Stage D1 — Micrometer and OTLP Observability

### Tests-first commit

- Commit: `3e90950 Stage D1: define OTLP tracing and bounded metric behavior`.
- Tests: OTLP tracing auto-configuration when an endpoint is supplied, and
  bounded route metric dimensions across multiple order identifiers.
- Expected-red command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.observability.OtlpTracingConfigurationTest`
  — **FAILED, 2m 13.450s** because no OpenTelemetry bean is configured without
  the Boot OTel starter.
- Metrics contract command:
  `$env:DOCKER_HOST='npipe:////./pipe/docker_engine'; .\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.persistence.PricingObservabilityIntegrationTest`
  — **FAILED, 2m 49.418s** because `/actuator/metrics/pricing.routing` returned
  404; Actuator metric exposure is not configured.
- First `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **FAILED, 41.485s** due to formatting in the new OTel test.
  `.\gradlew.bat --no-daemon spotlessApply`: **BUILD SUCCESSFUL, 40.086s**.
  Final `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **BUILD SUCCESSFUL, 1m 36.857s**.
- SpotBugs and root JaCoCo coverage verification were not run for this
  tests-only commit.

### Implementation commit

- Commit: `e221c84 Stage D1: configure optional OTLP metrics and tracing`.
- Added the Spring Boot OpenTelemetry starter, environment-backed OTLP trace
  and metrics endpoints/sampling, explicit health/metrics/Prometheus endpoint
  exposure, stable service naming, and the optional-export defaults. Removed
  redundant direct OTel bridge/exporter declarations now supplied by Boot.
  ADR 0013 is accepted.
- Targeted command:
  `$env:DOCKER_HOST='npipe:////./pipe/docker_engine'; .\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.observability.OtlpTracingConfigurationTest --tests com.lab.pricing.persistence.PricingObservabilityIntegrationTest`
  — **BUILD SUCCESSFUL, 3m 23.726s**; both tests passed, none skipped. The
  Postgres-backed test ran through Podman; the root JaCoCo report ran.
- Quality command:
  `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 3m 9.325s**. Root Checkstyle, SpotBugs, Spotless and
  pricing-core tests/JaCoCo coverage gate passed. Root tests were excluded
  because the focused tests ran separately.
- Full committed root selector command under Podman:
  `$env:DOCKER_HOST='npipe:////./pipe/docker_engine'; .\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.persistence.AuditSnapshotSerializerTest --tests com.lab.pricing.persistence.PricingPersistenceIntegrationTest --tests com.lab.pricing.persistence.PricingApiIntegrationTest --tests com.lab.pricing.persistence.KaratePriceApiContractTest --tests com.lab.pricing.persistence.HikariTransactionBoundaryTest --tests com.lab.pricing.persistence.PriceCalculationMapperTest --tests com.lab.pricing.persistence.PriceCalculationOpenApiContractTest --tests com.lab.pricing.events.PriceUpdateAvroCodecTest --tests com.lab.pricing.events.PriceUpdateIntegrationTest --tests com.lab.pricing.batch.PriceReconciliationProcessorTest --tests com.lab.pricing.batch.PriceReconciliationBatchIntegrationTest --tests com.lab.pricing.architecture.PricingCoreModuleBoundaryTest --tests com.lab.pricing.persistence.PricingRuntimeFlagsIntegrationTest --tests com.lab.pricing.persistence.PricingObservabilityIntegrationTest --tests com.lab.pricing.observability.OtlpTracingConfigurationTest`
  — **FAILED, 5m 30.461s** from one transient PostgreSQL container
  `NoHttpResponse`; 21 tests passed, one failed, none skipped. Retrying
  `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.persistence.PricingApiIntegrationTest`
  — **BUILD SUCCESSFUL, 2m 10.505s**; the failed test passed, none skipped.
- Datadog credentials/live SaaS export were not used; the optional agent
  continues to receive `DD_API_KEY` from the external environment.
- `git hook run pre-commit`: **BUILD SUCCESSFUL, 1m 28.842s**. Spotless and
  main/test Checkstyle passed.

## Stage D2 — Declarative Container and Cloud Delivery

### Tests-first commit

- Commit: `12f122c Stage D2: define container and cloud delivery contracts`.
- Tests: container runtime is non-root and embeds no secrets; Kubernetes
  deployment uses health probes, resource bounds, and external Secret
  references; local Kustomize and Argo CD point to the intended overlay; the
  mock-provider Terraform test enforces private, encrypted, cost-bounded Aurora.
- `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.architecture.KubernetesDeploymentManifestTest`
  — **FAILED, 1m 27.836s** because the local ConfigMap uses
  `OTEL_METRICS_EXPORT_ENABLED` instead of the application's
  `OTEL_METRICS_ENABLED` switch.
- `terraform test -no-color` with only the test file and lockfile present:
  **FAILED, 13.636s**; the four assertions cannot resolve the withheld Aurora
  module resources, as expected for tests-first.
- Terraform 1.17.0 was downloaded to a temporary directory and SHA-256
  verified against HashiCorp's published checksums. The binary and provider
  cache are local validation tooling only.
- `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **BUILD SUCCESSFUL, 1m 15.259s**.

### Implementation commit

- Commit: `ac9211f Stage D2: package and validate cost-bounded delivery assets`.
- Added a non-root JRE container image, `.dockerignore` exclusions for
  Terraform state/plans, hardened Kubernetes app settings, local OTLP-off
  defaults, a GitHub Argo CD source URL, and the locked Aurora Terraform
  example. ADR 0014 is accepted.
- `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.architecture.KubernetesDeploymentManifestTest`
  — **BUILD SUCCESSFUL, 1m 16.665s**; six manifest/image contract tests passed.
- `kubectl kustomize k8s/overlays/local` — **passed, 1.354s**; the rendered
  ConfigMap contains both OTLP export switches set to false.
- Terraform 1.17.0 command:
  `& $tf fmt -check -recursive terraform/aurora; & $tf -chdir=terraform/aurora validate -no-color; & $tf -chdir=terraform/aurora test -no-color`
  — **BUILD SUCCESSFUL, 1m 6.674s**; the mock-provider cost-safety test passed.
  No AWS plan/apply or cloud resource provisioning was run.
- `podman build --tag pricing-shadow-lab:local .` — **BUILD SUCCESSFUL,
  5m 11.672s**. Image inspection confirmed UID/GID `10001:10001` and the Java
  entrypoint.
- `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 3m 26.544s**. Checkstyle, Spotless, SpotBugs and the
  pricing-core JaCoCo coverage gate passed. Root tests were run separately.
- Datadog credentials and live SaaS export were not used; the agent remains
  optional and reads its API key from the external environment.
- GitLab CI was not run; the remote is GitHub.
- `git hook run pre-commit`: **BUILD SUCCESSFUL, 49.583s**. Spotless and
  main/test Checkstyle passed (UP-TO-DATE).

## Follow-Up Roadmap — Environment Routing

### Tests-first commit

- Commit: `fc6d324 Stage E1: define dev/stage routing configuration behavior`.
- The context-runner test verifies distinct dev/stage bucket modes, canary
  selection, and that changing an environment property source does not affect a
  running router until a new application context starts.
- Expected-red command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.persistence.EnvironmentPricingRouterTest`
  — **FAILED, 1m 7.876s** because the environment properties and router
  adapters do not exist yet; seven missing production symbols were reported.
- First `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **FAILED, 40.793s** due to formatting; `.\gradlew.bat --no-daemon spotlessApply`
  — **BUILD SUCCESSFUL, 35.575s**. Since the intentional red compile prevents
  `checkstyleTest`, `.\gradlew.bat --no-daemon spotlessCheck checkstyleMain`
  — **BUILD SUCCESSFUL, 1m 3.555s**.
- SpotBugs and JaCoCo coverage verification were not run for this tests-only
  commit.

### Implementation commit

- Commit: `a4e6855 Stage E1: add environment-backed dev/stage routing profiles`.
- Added bindable `pricing.routing` properties, a profile-selected environment
  router, and `application-dev.yml`/`application-stage.yml` routing values.
  PostgreSQL remains the default source when no profile source is selected.
  Existing contexts keep their startup-bound values; changes apply after an
  application context/pod restart. ADR 0016 is accepted, and the roadmap now
  records the follow-ups from the previous copy.
- Targeted command:
  `$env:DOCKER_HOST='npipe:////./pipe/docker_engine'; .\gradlew.bat --no-daemon :test --tests com.lab.pricing.persistence.EnvironmentPricingRouterTest --tests com.lab.pricing.persistence.PricingRuntimeFlagsIntegrationTest`
  — **BUILD SUCCESSFUL, 2m 22.612s**; one profile test and three PostgreSQL
  routing tests passed, none skipped. The root JaCoCo report ran.
- Quality command:
  `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 2m 31.920s**. Root Checkstyle, SpotBugs, Spotless and
  pricing-core tests/JaCoCo coverage gate passed. Root tests were excluded
  because the focused tests ran separately.
- `git hook run pre-commit`: **BUILD SUCCESSFUL, 46.234s**. Spotless and
  main/test Checkstyle passed (UP-TO-DATE).
- CI and cloud provisioning were not run.

## Follow-Up Roadmap — AWS Foundation

### Tests-first commit

- Commit: `669fbf2 Stage E2: define private AWS foundation guardrails`.
- Terraform mock tests cover immutable/scanned ECR, disabled EKS by default,
  main-branch-only GitHub OIDC trust, and private subnet/API settings when EKS
  is explicitly enabled.
- `terraform test -no-color` in `terraform/aws-foundation` with only the test
  harness and provider lock present — **FAILED, 12.447s** because the ECR/EKS
  resources were not declared; two dependent runs were skipped.
- `terraform fmt -check -recursive terraform/aws-foundation`:
  **BUILD SUCCESSFUL, 0.177s**.
- `git hook run pre-commit`: **BUILD SUCCESSFUL, 53.787s**; Spotless and
  main/test Checkstyle passed (UP-TO-DATE).

### Implementation commit

- Commit: `baa079e Stage E2: implement private ECR, OIDC and optional EKS foundation`.
- Added immutable/scanned/encrypted ECR with bounded lifecycle retention, an
  optional main-branch-scoped GitHub OIDC image-push role, and an opt-in EKS
  control plane using private subnets, a private API endpoint, and a rotating
  KMS key for Kubernetes secrets. EKS remains disabled by default. ADR 0017 is
  accepted.
- `terraform fmt -recursive`, `terraform validate -no-color`, and
  `terraform test -no-color` — **BUILD SUCCESSFUL, 53.967s**; all three
  AWS-mocked guardrail runs passed.
- `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 56.448s** (tasks up-to-date). Java quality gates and the
  pricing-core JaCoCo coverage gate passed.
- No AWS credentials were used and no plan/apply or cloud provisioning was
  run. GitHub Actions/CI was not run for this feature branch.
- `git hook run pre-commit`: **BUILD SUCCESSFUL, 52.625s**. Spotless and
  main/test Checkstyle passed (UP-TO-DATE).

## Follow-Up Roadmap — Immutable GitOps Delivery

### Tests-first commit

- Commit: `42d6fc8 Stage E3: define immutable GitOps promotion contracts`.
- Tests: SHA-tagged images, separate dev/stage Argo applications, manual stage
  promotion, ExternalSecret references, and a main-branch GitHub OIDC image
  publishing workflow.
- Expected-red command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.architecture.GitOpsPromotionManifestTest`
  — **FAILED, 1m 29.982s**, four tests failed because dev/stage overlays,
  ExternalSecrets, and the image-publishing workflow are not present yet.
- First `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **FAILED, 43.725s** because the new test needed repository formatting.
  `.\gradlew.bat --no-daemon spotlessApply` — **BUILD SUCCESSFUL, 40s**
  (Gradle-reported). Final `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **BUILD SUCCESSFUL, 40.180s**.

### Implementation commit

- Commit: `35ba51e Stage E3: deploy immutable images with Argo CD overlays`.
- Added a main-branch GitHub Actions workflow that assumes the repository-
  scoped AWS OIDC role and pushes commit-SHA-tagged images to ECR. Added
  separate dev/stage Kustomize overlays and Argo CD Applications; dev
  auto-syncs, stage requires an explicit sync. ExternalSecret resources refer
  to environment-specific AWS Secrets Manager keys; no secret values are
  committed. ADR 0018 is accepted.
- `.\gradlew.bat --no-daemon :test --tests com.lab.pricing.architecture.GitOpsPromotionManifestTest`
  — **BUILD SUCCESSFUL, 1m 11.868s**; four manifest/workflow contract tests
  passed.
- `kubectl kustomize` rendered `dev`, `stage`, and `local` overlays
  successfully. Rendered dev/stage outputs contain the ExternalSecret resource
  and immutable SHA tags; local OTLP exports remain disabled.
- JShell with cached SnakeYAML parsed `.github/workflows/publish-image.yml`
  and confirmed the `publish` job exists.
- `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 52.421s**. Root Checkstyle, SpotBugs, Spotless and the
  pricing-core JaCoCo coverage gate passed. Root tests were excluded because
  focused tests ran separately.
- No workflow was dispatched: AWS repository variables and cluster/External
  Secrets Operator configuration are intentionally not provisioned here.
- `git hook run pre-commit`: **BUILD SUCCESSFUL, 42.016s**. Spotless and
  main/test Checkstyle passed (UP-TO-DATE).

## Follow-Up Roadmap — Datadog OTLP Integration

### Tests-first commit

- Commit: `6e70bf5 Stage E4: define external Datadog OTLP configuration`.
- Test: fake API key and regional trace/metrics endpoints bind from environment
  without making a network request or exposing credentials in source.
- Expected-red command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.observability.DatadogOtlpConfigurationTest`
  — **FAILED, 1m 40.969s** because the `DD_API_KEY` header mapping was not
  configured.
- First `.\gradlew.bat --no-daemon spotlessCheck checkstyleTest`:
  **FAILED, 42.722s** due to formatting. `.\gradlew.bat --no-daemon spotlessApply`
  — **BUILD SUCCESSFUL, 37.298s**. First style rerun found a 104-character
  Checkstyle line (**1m 20.977s**); after wrapping it,
  `spotlessCheck checkstyleTest` **passed in 1m 7.420s**.
- SpotBugs and JaCoCo coverage verification were not run for this tests-only
  commit.

### Implementation commit

- Commit: `e4f4445 Stage E4: wire Datadog credentials to optional OTLP exporters`.
- Bound `DD_API_KEY` as the OTLP header for both traces and metrics, retained
  externally configurable regional endpoints, and kept exporters disabled by
  default. README documents the opt-in environment variables; ADR 0019 is
  accepted. No real API key or Datadog connection was used.
- `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.observability.DatadogOtlpConfigurationTest`
  — **BUILD SUCCESSFUL, 1m 32.415s**; one configuration test passed without
  network access.
- The first `.\gradlew.bat --no-daemon check -x :test --profile`:
  **FAILED, 1m 43.013s** because `AsyncShadowExecutorTest` timed out. Isolated
  retry `.\gradlew.bat --no-daemon :pricing-core:test --tests com.lab.pricing.core.shadow.AsyncShadowExecutorTest`
  — **BUILD SUCCESSFUL, 41.355s**. Full quality retry
  `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 1m 50.508s**; Checkstyle, Spotless, SpotBugs,
  pricing-core tests, and its JaCoCo coverage gate passed.
- CI and live Datadog export were not run; a real account key remains an
  external prerequisite.
- `git hook run pre-commit`: **BUILD SUCCESSFUL, 42.657s**. Spotless and
  main/test Checkstyle passed (UP-TO-DATE).

## ADR 0020 — GitHub Actions Terraform Delivery

### Tests-first commit

- Commit: `c65de25 test: specify Terraform deployment workflow contract`.
- Added workflow contract tests for pull-request validation, saved-plan
  visibility, OIDC permissions, and environment-gated application.
- Expected-red command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.architecture.TerraformGithubActionsWorkflowTest`
  — **FAILED, 1m 21.721s**; both tests failed because the Terraform workflow
  does not exist yet.
- The tests-only commit passed the local pre-commit Spotless and Checkstyle
  hook; Gradle reported **BUILD SUCCESSFUL, 1m 23s**.

### Implementation commit

- Commit: this implementation commit,
  `feat: add gated Terraform GitHub Actions workflow`.
- Added a one-time Terraform bootstrap for private versioned S3 state, GitHub
  OIDC, and distinct read-only plan and scoped apply roles. Bootstrap requires
  the expected AWS account ID and fails if the active credentials target a
  different account. Added an S3 backend to the foundation and a manual GitHub
  Actions validate/plan/apply workflow. The plan summary lists resource
  actions; Apply waits for the protected GitHub Environment and uses the same
  saved plan. Added ADR 0020 and setup/state migration instructions.
- Final focused command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.architecture.TerraformGithubActionsWorkflowTest`
  — **BUILD SUCCESSFUL, 57.064s**; workflow YAML parsed and both contract tests
  passed. Its JaCoCo report ran; a root coverage-verification gate is not
  configured.
- `terraform fmt -check -recursive terraform` — **PASS, 0.192s**.
- Terraform module initialization, validation, and mocked tests — **PASS**:
  bootstrap: init 6.113s, validate 10.426s, 5 tests 12.134s;
  AWS foundation: init 7.258s, validate 13.939s, 3 tests 12.321s;
  Aurora: init 7.270s, validate 16.992s, 1 test 11.027s.
- `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 2m 3.435s**. Spotless, Checkstyle, SpotBugs,
  pricing-core tests, and its JaCoCo coverage verification passed; the root
  test task was excluded because the focused workflow test ran separately.
- `git hook run pre-commit` — **BUILD SUCCESSFUL, 28.566s**; Spotless and
  main/test Checkstyle passed (UP-TO-DATE).
- First GitHub Terraform workflow run `51127052785` —
  **FAILED, validate job 14s** because the provider lock files lacked Linux
  package checksums. Added checksums with
  `terraform providers lock -platform=linux_amd64 -platform=windows_amd64`;
  `terraform init -backend=false -input=false -lockfile=readonly` then passed
  for all three modules.
- Corrected PR workflow run `51128506472` — **PASS, validate 36s**. Dependency
  submission run `51128486053` — **PASS, 38s**. Plan and Apply were skipped on
  the pull request as designed; no AWS credentials were used.
- At this point in the implementation commit, the bootstrap and main-branch
  workflow had not been applied. Later bootstrap execution is recorded below.

### Bootstrap local-state follow-up

- The first read-only bootstrap plan could not run because the bootstrap root
  declared the S3 backend it was supposed to create. Removed that self-referential
  backend block; bootstrap state remains local, while foundation state migrates
  to S3.
- `terraform -chdir=terraform/bootstrap plan -input=false -var aws_region=eu-north-1 -var expected_account_id=<project-account> -out=.terraform/bootstrap.tfplan`
  — **PASS, 12.075s**, 9 to add, 0 to change, 0 to destroy. The plan includes
  the private versioned/encrypted state bucket, GitHub OIDC provider, and
  separate plan/apply roles. `terraform show -no-color` confirmed the same
  plan; it was subsequently applied as recorded below.

### Bootstrap apply and state migration

- `terraform -chdir=terraform/bootstrap apply -input=false .terraform/bootstrap.tfplan`
  — **APPLY COMPLETE, 15.139s**; 9 added, 0 changed, 0 destroyed.
- `terraform -chdir=terraform/aws-foundation init -migrate-state -force-copy -input=false -backend-config=...`
  — **PASS, 17.992s**. Verified that the remote foundation state lists the
  existing ECR repository and lifecycle policy; the state object was 4,531
  bytes. Bootstrap state remains local and ignored by Git.
- Configured the `aws-terraform-plan` and `aws-terraform-apply` environments,
  restricted both to `main`, and set the apply reviewer. Added non-secret
  GitHub variables for the AWS Region, state bucket, OIDC roles/provider, and
  ECR repository.
- Main workflow run `51140044560` passed validation, then the plan job failed
  at OIDC role assumption; Apply was skipped. CloudTrail showed that GitHub
  used immutable owner/repository IDs in its OIDC subject while the IAM trust
  still used the legacy name-only subject. The trust-policy correction is
  pending; no ECR publisher role or application image has been created.

## GitHub OIDC Variable Name Follow-Up

### Tests-first commit

- Commit: `bebdae4 test: reject reserved GitHub variable names`.
- Expected-red command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.architecture.TerraformGithubActionsWorkflowTest`
  — **FAILED, 1m 17.184s** because the workflow referenced a repository
  variable with GitHub's reserved `GITHUB_` prefix.

## Phase 46 — Transactional Price-Update Outbox

### Tests-first commit

- Commit: `875d3da53903ac3435b160100a755751daa49efa`
  (`test: define transactional Kafka outbox behavior`).
- Added PostgreSQL/Embedded Kafka integration cases for atomic outbox writes,
  duplicate suppression, bounded retries, dead-lettering, and replay.
- Expected-red command:
  `.\gradlew.bat :test --tests com.lab.pricing.events.PriceUpdateOutboxIntegrationTest --tests com.lab.pricing.events.PriceUpdateOutboxDeliveryTest`
  — **FAILED as expected, 125.69s**; 3 tests failed because the outbox schema
  and publisher did not exist yet. The first application had no downstream
  event, the conflicting event did not roll back, and the delivery test could
  not query the absent outbox table.
- `.\gradlew.bat :compileTestJava :checkstyleTest :spotlessJavaCheck` —
  **PASS, 18.63s**. The commit hook also passed Spotless and Checkstyle
  (Gradle-reported 56s).
- SpotBugs and JaCoCo coverage verification were not run for this commit.
  JaCoCo report generation ran as the test task finalizer; the root project
  has no coverage-verification task.

### Implementation commit

- Commit: this implementation commit,
  `feat: add transactional price update outbox`.
- Added a PostgreSQL outbox written in the same transaction as a successful
  versioned price update. A separately gated scheduled publisher uses leased
  claims, the existing Avro payload, a stable Kafka key, capped exponential
  retry, a database dead-letter state, and explicit replay. The flag defaults
  off; no Kubernetes, Terraform, image-pin, or cloud resources changed.
- First `.\gradlew.bat clean check --profile` attempt:
  **FAILED, 353.80s** due to a transient Podman/Testcontainers
  `NoHttpResponseException` while starting PostgreSQL for the existing
  `PricingApiIntegrationTest`. The Phase 46 tests passed in that run.
- `.\gradlew.bat :test --tests com.lab.pricing.persistence.PricingApiIntegrationTest`
  — **PASS, 99.47s** on isolated retry.
- `.\gradlew.bat check --profile` — **PASS, 523.78s** wall time
  (Gradle profile total: 8m42.83s). All 67 tests passed with 0 failures,
  errors, or skips. The profile reports root `:test` at 4m20.65s and
  `:jacocoTestReport` at 9.219s; task durations overlap and are not additive.
- After strengthening the outbox integration test to send through the inbound
  Kafka listener, outbox, and downstream topic,
  `.\gradlew.bat :test --tests com.lab.pricing.events.PriceUpdateIntegrationTest --tests com.lab.pricing.events.PriceUpdateOutboxIntegrationTest --tests com.lab.pricing.events.PriceUpdateOutboxDeliveryTest :checkstyleTest :spotlessJavaCheck`
  — **PASS, 159.25s**; all 6 focused tests passed. The full project check
  above predates only this test-harness change; production code was unchanged.
- `.\gradlew.bat :spotbugsMain :spotbugsTest` — **PASS, 32.75s** on the
  final production and test sources.
- Spotless, Checkstyle, and SpotBugs passed. JaCoCo reports were generated and
  the `pricing-core`, `pricing-engine-quarkus`, `pricing-engine-service`, and
  `workflow-core` coverage-verification gates passed. Root-wide coverage
  verification is not configured.
- `git hook run pre-commit` — **PASS, 57.08s**; Spotless and main/test
  Checkstyle passed.
- GitHub PR checks were not available at implementation commit time. No image
  was promoted or deployed.

### Implementation commit

- Commit: this implementation commit,
  `fix: use an allowed GitHub OIDC variable name`.
- Renamed the repository variable to `AWS_GITHUB_OIDC_PROVIDER_ARN` in the
  workflow and setup documentation. The repository variable and ECR URL have
  been configured; no workflow plan or apply was dispatched.
- `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.architecture.TerraformGithubActionsWorkflowTest`
  — **BUILD SUCCESSFUL, 1m 4.842s**; both workflow contract tests passed.
- CI is pending until the branch is pushed and its pull request is validated.

## GitHub Immutable OIDC Subject Follow-Up

### Tests-first commit

- Commit: `807fc66 test: require immutable GitHub OIDC subjects`.
- `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.architecture.TerraformGithubActionsWorkflowTest`
  — **FAILED, 1m 8.948s**; the workflow did not yet pass the immutable GitHub
  owner/repository ID variables.
- `terraform -chdir=terraform/bootstrap test` with an isolated Terraform data
  directory — **FAILED, 13.143s**; plan/apply trust still used the legacy
  name-only subject.
- `terraform -chdir=terraform/aws-foundation test` with an isolated Terraform
  data directory — **FAILED, 12.085s**; the image-publisher role trust still
  used the legacy subject.

### Implementation commit

- Commit: this implementation commit,
  `fix: trust immutable GitHub OIDC subject IDs`.
- Updated bootstrap plan/apply and ECR-publisher roles to build OIDC subjects
  from GitHub owner/repository IDs. Added the matching Terraform variables,
  GitHub Actions inputs, documentation, and account-trust tests.
- `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.architecture.TerraformGithubActionsWorkflowTest`
  — **BUILD SUCCESSFUL, 1m 11.794s**; workflow contract tests passed.
- `terraform fmt -check -recursive terraform` — **PASS, 0.202s**.
- Terraform module initialization, validation, and mocked tests — **PASS**:
  bootstrap: 5 tests in 13.286s; AWS foundation: 3 tests in 9.492s; Aurora:
  1 test in 9.951s.
- `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 2m 18.303s**; Spotless, Checkstyle, SpotBugs,
  pricing-core tests, and its JaCoCo coverage verification passed. Root tests
  were excluded because the focused workflow test ran separately.
- Read-only local bootstrap plan:
  `terraform -chdir=terraform/bootstrap plan -input=false -var ... -out=.terraform/oidc-subject.tfplan`
  — **PASS, 17.024s**, 0 to add, 2 to change, 0 to destroy. Only the plan/apply
  role trust policies switch to the immutable OIDC subject. The saved plan is
  local and has not been applied; wait for PR merge, then verify it is current.
- GitHub CI for this follow-up PR is pending. The failed main workflow run
  `51140044560` never reached Terraform plan, and its Apply job was skipped.

## ADR 0021 — Transport-Neutral Workflow Core

### Tests-first commit

- Commit: `1382fde test: define tenant-scoped workflow execution behavior`.
- Expected-red command:
  `.\gradlew.bat --no-daemon clean :test --tests com.lab.platform.workflow.WorkflowExecutionTest`
  — **FAILED, 54.144s**; all five cases failed because the workflow aggregate
  and backoff model do not exist yet (`ClassNotFoundException`).
- The tests-only commit initially had a Spotless formatting failure; after
  `.\gradlew.bat --no-daemon spotlessApply`, the pre-commit Spotless and
  Checkstyle hook passed (**BUILD SUCCESSFUL, 45s**, Gradle-reported).

### Implementation commit

- Commit: `de209a9 feat: add transport-neutral workflow lifecycle core`.
- Added the pure-Java `workflow-core` subproject and immutable tenant-scoped
  execution state machine with bounded attempts, full-jitter exponential
  backoff, sanitized failure codes, retry timing, and dead-letter transition.
  Added a 90.01% line/branch JaCoCo gate, architecture/roadmap docs, ADR 0021,
  and the vendor-neutral observability ADR 0022 and pricing comparison.
- Moved the initial reflection-based red contract tests into the new Gradle
  subproject with compile-time typed tests. Added coverage for every workflow
  status invariant, input bounds, retry deadlines, jitter, and tenant-scoped
  identity.
- `.\gradlew.bat --no-daemon clean :workflow-core:test` —
  **BUILD SUCCESSFUL, 25.179s**; initial typed transition tests passed.
- `.\gradlew.bat --no-daemon spotlessApply :workflow-core:check --profile` —
  **BUILD SUCCESSFUL, 49.633s** after adding invariant and boundary cases.
  Final JaCoCo: **99% lines, 94% branches**; the 90% line/branch gate passed.
- `.\gradlew.bat --no-daemon clean :test --tests com.lab.pricing.architecture.PricingCoreModuleBoundaryTest --tests com.lab.pricing.architecture.GitOpsPromotionManifestTest --tests com.lab.pricing.architecture.TerraformGithubActionsWorkflowTest`
  — **BUILD SUCCESSFUL, 2m 32.660s**; existing architecture, GitOps, and
  Terraform workflow contracts passed with the new module included.
- `.\gradlew.bat --no-daemon check -x :test --profile` —
  **BUILD SUCCESSFUL, 3m 1.062s**. Root Checkstyle, Spotless, SpotBugs,
  pricing-core tests and coverage, workflow-core tests and coverage all passed.
  Root tests were excluded because the selected root tests ran separately.
- `git hook run pre-commit` — **BUILD SUCCESSFUL, 26.706s**; Spotless and
  Checkstyle passed across root and both pure-Java modules.
- `terraform fmt -check -recursive terraform` — **PASS, 0.277s**.
- The feature has not been pushed. The AWS Apply deployment `51170459935`
  remains waiting for manual approval; no app/runtime resources were applied.
- GitHub CI for this branch was not run because the feature is local-only.
- `git commit -m "feat: add transport-neutral workflow lifecycle core" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"`
  — **COMMIT SUCCESSFUL, 26.578s total including the local pre-commit hook**.

## ADR 0022 — Vendor-Neutral Observability

- Added a sourced comparison of Grafana Cloud Free, New Relic Free, Datadog,
  Amazon Managed Grafana, and CloudWatch in
  `docs/platform-evolution.md`. Detailed account-budget and deployment notes
  remain only in the ignored local guide.
- Pricing research is informational and regional/account eligibility varies;
  no vendor account was connected and no telemetry was sent.
- Root quality gates passed as recorded above. Cloud deployment and workflow run
  #51170459935 Apply remain untouched; the user requested no push.
