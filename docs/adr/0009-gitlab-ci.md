# ADR 0009: Make CI the Quality-Gate Entry Point

- Status: Superseded by ADR 0031

## Context

The same tests and static checks should run locally and before GitLab changes
are merged.

## Decision

Use GitLab CI to run Gradle `check`, publish test/coverage reports, and build a
container image when a Dockerfile is present. The verification job uses
Docker-in-Docker so Testcontainers-backed integration tests can run.

## Consequences

- The build remains the source of truth for Java quality gates.
- A local pre-commit hook runs fast formatting and Checkstyle gates.
- Track the Gradle wrapper as executable for Linux CI and dependency submission.
- Docker-in-Docker requires a compatible runner; a rootless builder is an
  alternative when privileged runners are unavailable.
- The packaging job remains skipped until the container stage adds a Dockerfile.
- This GitLab-specific pipeline definition was retired after GitHub Actions
  became the active repository CI provider. ADR 0031 records the current
  verification workflow; this ADR remains as historical context.
