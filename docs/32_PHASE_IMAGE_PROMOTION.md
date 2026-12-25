# Phase 32 — Dev and Stage Image Promotion

## Image

The corrected BootJar was published from main merge commit
`7883a02a387e7663a9429e75fb04b60729184e5b`.

- Immutable tag: `sha-7883a02a387e7663a9429e75fb04b60729184e5b`.
- ECR digest: `sha256:e4fed7770a34aa9af44ce32ada15927386a9f37b15d22f9165ae2b569b139108`.
- Image publication workflow run `51836421370` succeeded in 1m9s.

## Tests-only commit

- Commit `f6030975eeb0ce10e8162f96a56fd9154e2b2975`:
  `test: pin dev and stage to the corrected immutable image`.
- The focused promotion test failed as expected before the overlays changed,
  exit 1, 64.37 s.

  ```powershell
  $test = 'com.lab.pricing.architecture.GitOpsPromotionManifestTest.' +
      'devAndStageUseSeparateProfilesAndImmutableImages'
  .\gradlew.bat :test --tests $test --rerun-tasks --console=plain
  ```

- Pre-commit Spotless and Checkstyle passed, 75 s:

  ```sh
  sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest
  ```

## Implementation commit

- Commit `5d38d0190e3ff80df34bb88d8d7847729f5df451`:
  `chore: promote corrected image to dev and stage`.
- Updated both environment overlays to the published immutable image tag.
- Focused promotion test passed, 29.54 s:

  ```powershell
  $test = 'com.lab.pricing.architecture.GitOpsPromotionManifestTest.' +
      'devAndStageUseSeparateProfilesAndImmutableImages'
  .\gradlew.bat :test --tests $test --rerun-tasks --console=plain
  ```

- `kubectl kustomize k8s/overlays/dev` passed in 1.30 s; the output uses the
  expected immutable ECR tag.
- `kubectl kustomize k8s/overlays/stage` passed in 1.27 s; the output uses the
  expected immutable ECR tag.
- Spotless and Checkstyle passed in 46.03 s:

  ```powershell
  .\gradlew.bat --no-daemon spotlessCheck checkstyleMain checkstyleTest --console=plain
  ```
- The implementation commit's pre-commit Spotless and Checkstyle hook passed
  in 36 s:

  ```sh
  sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest
  ```
- PR #30 merged as `3dc8aecfb1e73d21c30dd773a41471761ca3de68`. Its
  `submit-gradle` dependency-submission check passed in 54 s; it did not run
  the Java test suite.
- SpotBugs and coverage verification were not run; this change only updates
  the expected image tag and two deployment manifests. The focused test run
  generated the JaCoCo report.

## Rollout result

Dev auto-synced and became Healthy before stage was explicitly synced at main
revision `3dc8aecfb1e73d21c30dd773a41471761ca3de68`. The cluster, dev, and
stage Argo Applications are all `Synced` and `Healthy`.

Each environment has one ready application pod and one ready PostgreSQL pod.
Both 5 GiB gp3 database PVCs are `Bound`. Dev and stage readiness endpoints
returned `UP` through temporary local port-forwards in 4.61 s total.

The app and Argo CD services are `ClusterIP`; they are not publicly exposed.
