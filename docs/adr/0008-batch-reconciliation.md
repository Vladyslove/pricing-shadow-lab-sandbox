# ADR 0008: Reconcile Pricing as an Offline Batch

- Status: Proposed — tests define reconciliation and restart behavior

## Context

Comparing a large set of existing price results should not add work to the
synchronous checkout request.

## Decision

Use a Spring Batch job to read reconciliation candidates, compare results, and
persist a durable outcome separately from request handling. Tests require
bucket-scoped processing, deterministic diff categories, idempotent reruns, and
restart after correcting invalid candidate data. Mapping tests also protect
the distinction between source and target currencies.

## Consequences

- Batch processing can be restarted and monitored independently.
- The batch remains part of the same deployable until independent operations
  justify a separate service.
- The tests-first commit is expected to fail until the batch job is implemented.
