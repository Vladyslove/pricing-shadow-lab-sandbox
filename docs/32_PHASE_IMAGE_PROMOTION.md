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

- Commit: this implementation commit, `promote dev and stage to the corrected
  immutable image`. Its SHA is recorded in Git history and the PR.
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
- CI and Argo rollout: pending.
- SpotBugs and coverage verification were not run; this change only updates
  the expected image tag and two deployment manifests. The focused test run
  generated the JaCoCo report.

## Rollout plan

Dev is configured for automatic Argo CD sync. Stage requires an explicit sync
after the corrected image is published and dev is healthy.
