# ADR 0016: Version Environment Routing Flags and Restart Semantics

- Status: Proposed — profile behavior is specified by tests

## Context

The PostgreSQL-backed router supports shared, per-request changes. Separate
development and staging exercises also need reviewable configuration that can
be promoted through Git and rolled back with a commit.

## Decision

Keep PostgreSQL routing as the default. Add explicit `dev` and `stage` Spring
profiles that select version-controlled routing settings. Environment-backed
settings are bound at application startup; editing a ConfigMap or profile file
does not hot-reload a running process and requires a rollout/restart. Keep
secrets out of profile configuration.

## Consequences

- Development and staging can exercise different bucket modes and canary
  percentages without changing the PostgreSQL baseline.
- Tests model that an existing application context retains its startup
  configuration and a newly started context observes the promoted profile.
- Git history provides a reviewable rollback path; Kubernetes rollout status
  must be observed before promotion.
- This is a local learning path. Multi-environment cluster isolation and live
  promotion remain separate cloud exercises.
