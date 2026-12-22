# ADR 0012: Read Shared Runtime Routing Configuration From PostgreSQL

- Status: Proposed — routing behavior is specified by integration tests
- Date: 2026-12-20

## Context

An in-memory feature flag differs between application instances and disappears
on restart. The lab needs a simple way to demonstrate shared bucket routing
and a global kill switch.

## Decision

Store per-bucket mode/canary percentage and the global kill switch in
PostgreSQL. Read them for each routing decision inside a repeatable-read
transaction. Keep bucket configurations independent, apply the global kill
switch to every bucket, and do not expose an unauthenticated write endpoint.

## Consequences

- Configuration changes are visible to all instances on subsequent requests
  without rebuilding the application image.
- Database reads become part of the routing path and must be monitored.
- The PostgreSQL-backed adapter is a learning baseline, not the final
  multi-environment GitOps design. A follow-up will compare version-controlled
  environment configuration and its rollout/restart semantics.
- Integration tests verify live setting changes, per-bucket isolation, global
  kill-switch precedence, and rejection of unauthenticated writes.
