# ADR 0007: Version Kafka Events With Avro

- Status: Proposed — schema and ordering behavior are defined by tests

## Context

Event consumers can retry messages, observe duplicates, and receive versions
that are no longer current.

## Decision

Use an Avro schema for the price-update event and guard database upserts with
the event version. Contract tests require decimal-safe amount serialization,
input validation, and idempotent handling of duplicate or out-of-order
versions, including events consumed from Kafka.

## Consequences

- Event payload changes require compatibility review.
- Replayed or stale events should not overwrite newer persisted state.
- The tests-first commit is expected to fail until the event adapters exist.
