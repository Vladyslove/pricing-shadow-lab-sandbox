# ADR 0031: Run Gradle Verification in GitHub Actions

- Status: Accepted

## Context

The repository is hosted on GitHub and initially had no repository-owned Java
verification workflow. GitHub's `submit-gradle` check is dependency submission,
not a Java test/build result. A legacy `.gitlab-ci.yml` described duplicate
Gradle verification and image builds, but no GitLab remote or active GitLab
runner was configured for this repository.

Pull requests need a visible, repeatable Java quality check on the hosting
platform. The integration tests use Testcontainers and therefore need a runner
with Docker. AWS image publishing remains a separate, main-branch operation.

## Decision

- Add a GitHub Actions workflow that runs
  `./gradlew --no-daemon clean check` on pull requests to `main`, pushes to
  `main`.
- Use an Ubuntu-hosted runner with Java 21 and the Gradle wrapper. Upload test
  and JaCoCo reports as a seven-day artifact.
- Grant only `contents: read`; do not use AWS credentials, publish images, or
  apply infrastructure in the verification job.
- Retire `.gitlab-ci.yml` and use GitHub Actions as the repository's sole CI
  provider. Keep image publishing in the separate main-branch workflow.

## Consequences

- GitHub pull requests receive a visible Gradle test and quality-gate check,
  including Docker-backed Testcontainers tests.
- There is one repository-owned Gradle CI path, avoiding duplicate full
  verification runs across GitHub and GitLab.
- The status check is informational until repository branch protection
  explicitly requires it; this ADR does not change branch protection.
- Image publishing and AWS operations remain separate from PR validation.
- Historical GitLab CI configuration and verification records remain in the
  verification log only; no GitLab runner execution was confirmed.

## Evidence

- `docs/verification-log.md` records that GitLab CI lint and a remote pipeline
  were not run and that no GitLab remote was configured.
- `.github/workflows/gradle-verify.yml`
- `README.md` Build and Tests / CI sections
