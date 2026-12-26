# ADR 0031: Run Gradle Verification in GitHub Actions

- Status: Accepted

## Context

The repository is hosted on GitHub and pull requests currently have no
repository-owned Java verification workflow. GitHub's `submit-gradle` check is
dependency submission, not a Java test/build result. The repository also has a
GitLab CI definition that runs Gradle `clean check` and builds service images.

Pull requests need a visible, repeatable Java quality check on the hosting
platform. The integration tests use Testcontainers and therefore need a runner
with Docker. AWS image publishing remains a separate, main-branch operation.

## Decision

- Add a GitHub Actions workflow that runs
  `./gradlew --no-daemon clean check` on pull requests to `main`, pushes to
  `main`, and pushes to `feature/phase-*` branches.
- Use an Ubuntu-hosted runner with Java 21 and the Gradle wrapper. Upload test
  and JaCoCo reports as a seven-day artifact.
- Grant only `contents: read`; do not use AWS credentials, publish images, or
  apply infrastructure in the verification job.
- Keep `.gitlab-ci.yml` unchanged for now. Its existing pipeline remains a
  separate configured path; rationalizing CI providers is a future decision.

## Consequences

- GitHub pull requests receive a visible Gradle test and quality-gate check,
  including Docker-backed Testcontainers tests.
- The GitLab pipeline currently duplicates Gradle verification and builds
  service images. Its runner execution is independent of GitHub Actions.
- The status check is informational until repository branch protection
  explicitly requires it; this ADR does not change branch protection.
- Image publishing and AWS operations remain separate from PR validation.

## Evidence

- `.gitlab-ci.yml`
- `.github/workflows/gradle-verify.yml`
- `README.md` Build and Tests / CI sections
