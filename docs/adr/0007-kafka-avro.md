# ADR 0007: Version Kafka Events With Avro

- Status: Accepted

## Context

Event consumers can retry messages, observe duplicates, and receive versions
that are no longer current.

## Decision

Use an Avro schema for the price-update event and guard database upserts with
the event version. Contract tests require decimal-safe amount serialization,
input validation, and idempotent handling of duplicate or out-of-order
versions, including events consumed from Kafka. Keep ingestion disabled by
default and configure byte-array Kafka serializers for the Avro payload.

## Consequences

- Event payload changes require compatibility review.
- Replayed or stale events should not overwrite newer persisted state.
- Kafka ingestion can be enabled and configured per environment.
- Consumer integration tests poll database state with retryable assertions.
