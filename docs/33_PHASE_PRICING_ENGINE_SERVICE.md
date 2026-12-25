# Phase 33 — Stateless Pricing Engine Service

## Boundary

- `pricing-engine-service` hosts new pricing, legacy pricing, and shadow
  comparison behind internal REST/JSON endpoints.
- `pricing-contracts` holds the shared immutable request and result records.
- The persistence/orchestration service owns PostgreSQL, REST/GraphQL, batch,
  bucket routing, canary decisions, and the kill switch. It calls the engine,
  persists the selected result, and returns the route and any shadow diff.
- `pricing-core` is no longer a runtime dependency of the persistence service.
  The standalone CLI demo remains available with `:pricing-core:run`.
- The local Kustomize overlay contains both services. Dev/stage promotion is
  pending publication of the new immutable engine image.

## Cost

The estimated baseline remains about $4.79/day. The new service adds one
200m CPU / 256 MiB pod in each environment, for 400m CPU / 512 MiB total
requests. On the current node, requested resources rise from 1100m/1732 MiB to
about 1500m/2244 MiB, with no planned new worker, database, volume, cluster, or
load balancer. Expected compute-cost increase: about $0/day. ECR image storage
is additional and depends on image size.

The node group is fixed at one worker and the Kubernetes Metrics API is not
installed, so actual memory headroom is unknown. If another `c7i-flex.large`
is needed, budget roughly +$2.18/day (+$15.25/week).

## Tests-only commit

- Commit `d4e319bdbba0affa88533791311f7542e4f3e677`:
  `test: define the pricing engine service boundary`.
- `PricingEngineServiceBoundaryTest` compiled and failed as expected before
  implementation: 7 tests failed because the modules, APIs, image workflow,
  and manifests did not yet exist. Result: **expected red**, 30.27 s.

  ```powershell
  $test = 'com.lab.pricing.architecture.PricingEngineServiceBoundaryTest'
  .\gradlew.bat :test --tests $test --rerun-tasks --console=plain
  ```

- The pre-commit Spotless and Checkstyle hook passed in 47 s:

  ```sh
  sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest
  ```

## Implementation commit

- Commit `4a51a3825db1f3f15a70caaa5eed6d7b320525cd`:
  `feat: split pricing engine into a stateless service`.
- PR #32 merged as `1c7d79511318fbf3d29af22a59335ec90836c0e9`; its
  `submit-gradle` dependency-submission check passed in 1m17s, but did not run
  the Java test suite.
- `.\gradlew.bat clean check --console=plain --profile`: **passed**, 305.64 s.
  The JUnit reports contain 54 tests, 0 failures, and 11 skipped Testcontainers
  tests; the local Docker CLI is not installed.
- Implementation pre-commit `.\gradlew.bat --no-daemon spotlessCheck
  checkstyleMain checkstyleTest --console=plain` passed in 49.92 s.
  - The Gradle profile recorded root task durations: tests 1m9.30s; Checkstyle
    main/test 44.646/46.997s; SpotBugs main/test 35.929/40.931s; JaCoCo report
    6.529s; Spotless Java check 0.059s.
  - `pricing-core`: tests 15.052s; Checkstyle main/test 1m15.30s/1m15.16s;
    SpotBugs main/test 1m19.85s/1m20.22s; coverage verification 0.614s;
    JaCoCo report 4.886s.
  - `workflow-core`: tests 19.112s; Checkstyle main/test 59.106s/57.107s;
    SpotBugs main/test 39.609s/38.160s; coverage verification 0.229s;
    JaCoCo report 1.259s.
  - `pricing-engine-service`: tests 1m22.51s; Checkstyle main/test
    58.413s/1m2.03s; SpotBugs main/test 22.060s/23.522s; coverage verification
    0.261s; JaCoCo report 0.920s.
  - `pricing-contracts`: Checkstyle main 56.180s and SpotBugs main 33.720s; no
    tests or coverage gate.
  - Spotless Java check durations: root 0.059s, contracts 0.002s, core 0.009s,
    engine 0.004s, workflow 0.005s. Aggregate `spotlessCheck` tasks were
    UP-TO-DATE. All quality gates and reports passed.
- `kubectl kustomize k8s/overlays/local`: passed in 0.44 s and rendered the
  persistence service, pricing engine, and PostgreSQL. Dev and stage overlays
  also rendered successfully; they remain unchanged pending image promotion.
- No local Docker image build was run. Main image publication workflow
  `51857310728` succeeded in 2m1s.
- Persistence image `sha-1c7d79511318fbf3d29af22a59335ec90836c0e9`:
  digest `sha256:aca7d4d7f4f92b516441d5ab25b6bdf1838f22e951f47558fcb76e8bb1d6fcac`,
  219,666,666 bytes.
- Engine image `engine-sha-1c7d79511318fbf3d29af22a59335ec90836c0e9`:
  digest `sha256:5a589320726315fae426d9ffcadf44bc3b53ddc2fd7a2a32c03047e389555ce3`,
  135,873,337 bytes.
- At $0.10/GB-month, one engine image of this size is roughly $0.014/month
  before shared-layer deduplication and lifecycle cleanup.
- The first deployment revealed the RestClient startup issue tracked in
  Phase 35. PR #34 merged the fix; replacement images were published from
  `46ee58523e349420e0a523bff264340945440832`.
- The first dev rollout of the API image exposed a missing `RestClient.Builder`
  bean; the engine itself became Ready. See Phase 35 for the startup fix and
  Phase 36 for the fixed-image re-promotion.

## Deployment status

No AWS resources or worker nodes were added. Promotion PR #33 introduced the
engine workload in dev/stage; the initial persistence image crash-looped in
dev. The RestClient startup fix is merged, but its replacement tags still need
promotion before dev becomes Healthy and stage is manually synced.
