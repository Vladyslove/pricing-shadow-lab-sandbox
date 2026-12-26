# ADR 0021: Keep Reliable Workflow Rules in a Transport-Neutral Core

- Status: Accepted for the workflow lifecycle foundation

## Context

The lab has useful pricing-specific migration examples, but reliable backend
engineering also needs domain-neutral treatment of asynchronous work:
tenant-scoped deduplication identity, attempt tracking, bounded retry, and
terminal failure. Implementing these rules inside one queue listener would tie
business lifecycle to a transport and make failure behavior difficult to test.

## Decision

Add `workflow-core` as a framework-independent Java module in the existing
modular monolith. Model an immutable workflow execution with explicit accepted,
running, retry-wait, succeeded, and dead-lettered states. Bound attempts and use
capped exponential full jitter. Pass time and jitter into the domain operations
so transitions are deterministic in tests.

Keep the persistence/API/worker integration out of this initial slice.
Future adapters must atomically persist the execution change and an outbox
record, enforce a unique `(tenant_id, idempotency_key)` constraint, and handle
at-least-once delivery idempotently.

## Consequences

- Pricing remains a useful example domain but is no longer the sole platform
  theme.
- SQS, Kafka, HTTP callbacks, and batch execution can share the same tested
  workflow lifecycle without making the domain core transport-aware.
- The current module is an in-memory immutable model only; it does not promise
  durable idempotency, scheduling, leases, queue delivery, or multi-tenant
  authorization.
- The workflow capability remains a module in the persistence service until
  scaling, ownership, security, or availability evidence supports extracting it.
- Phase 50 adds internal durable intake and outbox persistence in the API
  service; it does not add a worker, transport publisher, or authentication.
  See ADR 0030.
