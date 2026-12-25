# Phase 35 — RestClient Startup Configuration

## Cause

The first dev rollout of the split service exposed a startup failure in the
updated persistence image: `PricingEngineClientConfiguration` injected a
`RestClient.Builder`, but the persistence application does not auto-configure
that bean. The new pricing engine itself started and became Ready; the previous
API ReplicaSet remained available while the new API pod crash-looped.

## Tests-only Commit

- Commit `f80835f6ae36899582c5bbe28e1cf52feff3a11a`:
  `test: prevent pricing client startup dependency failures`.
- The configuration-boundary test failed as expected before the fix because
  the bean used an unavailable Boot-provided builder. Result: **expected red**,
  24.67 s.

  ```powershell
  $test = 'com.lab.pricing.architecture.PricingEngineServiceBoundaryTest.' +
      'restClientConfigurationDoesNotRequireABootBuilderBean'
  .\gradlew.bat :test --tests $test --rerun-tasks --console=plain
  ```

- Pre-commit Spotless and Checkstyle passed in 50 s:

  ```sh
  sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest
  ```

## Implementation Commit

- Commit `d88d5a333d5f61affb71a060ccdf334b886ba285`:
  `fix: create pricing RestClient without Boot auto-configuration`.
- `PricingEngineClientConfiguration` now builds a `RestClient` directly and
  keeps the 2-second connect and 3-second read timeouts.
- The focused configuration test passed in 34.88 s.
- Implementation pre-commit Spotless and Checkstyle passed in 48.02 s:

  ```powershell
  .\gradlew.bat --no-daemon spotlessCheck checkstyleMain checkstyleTest --console=plain
  ```

- `.\gradlew.bat clean check --console=plain --profile`: **passed**, 390.79 s.
  Root JUnit reports contain 56 tests, 0 failures, and 11 skipped
  Testcontainers tests because Docker is not installed locally. Spotless,
  Checkstyle, SpotBugs, JaCoCo reports, and all configured coverage gates
  passed.
- The Gradle profile recorded root task durations: tests 2m7.22s; Checkstyle
  main/test 17.942/56.471s; SpotBugs main/test 1m2.05/1m7.70s; JaCoCo report
  8.750s; Spotless Java check 0.020s.
- Module tests took `pricing-core` 33.503s, `workflow-core` 19.788s, and
  `pricing-engine-service` 1m3.22s; their coverage gates and reports passed.
- PR #34 merged as `46ee58523e349420e0a523bff264340945440832`. The
  `submit-gradle` dependency-submission check passed in 59 s; it did not run
  Java tests.
- Main image workflow `51861962408` published replacement persistence and
  engine images in 2m3s. Phase 36 records their tags and promotion.
- Persistence tag `sha-46ee58523e349420e0a523bff264340945440832` has digest
  `sha256:058509b7a2a4e37f6efec520fb96f915bafeba95775ffd2ccf01975e026032cb`
  and size 219,666,703 bytes.
- Engine tag `engine-sha-46ee58523e349420e0a523bff264340945440832` has digest
  `sha256:851944f2fb6e0bd9ce9f2479e570fd3043cb62855c5e0bc4ef9a99bf3bda56c5`
  and size 135,873,323 bytes.

## Deployment Status

The engine pod is Ready in dev. The previously promoted persistence image
continues to crash at startup, while the previous ReplicaSet serves. The fixed
image is published but not yet promoted. Stage remains manual-sync and on its
prior image until phase 36.
