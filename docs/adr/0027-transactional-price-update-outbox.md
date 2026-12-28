# ADR 0027: Publish Applied Price Updates Through a Transactional Outbox

- Status: Accepted

## Context

The persistence service consumes versioned Avro price updates from Kafka and
applies only versions newer than the current PostgreSQL value. Publishing a
downstream event directly after the database write could lose the event if the
process stops between the database commit and Kafka send.

The lab needs a bounded Kafka reliability exercise without deploying a broker
or changing the existing Kubernetes workloads.

## Decision

- When `pricing.outbox.enabled` is true, `PriceUpdateService.apply` writes the
  existing Avro payload to `price_update_outbox` in the same PostgreSQL
  transaction as a successful versioned price upsert. Stale and duplicate
  versions do not create outbox rows.
- A conditional scheduled publisher claims due rows with PostgreSQL
  `FOR UPDATE SKIP LOCKED`, assigns a bounded lease, and sends them to the
  separate `price-update-applied` topic with the stable event ID as the key.
- A row becomes `PUBLISHED` only after Kafka acknowledges the send. Delivery is
  at-least-once: a crash after Kafka acceptance but before the database update
  can cause a duplicate, so consumers must be idempotent.
- Failed sends use capped exponential backoff. Expired final attempts enter a
  database-backed `DEAD_LETTERED` state; an internal replay service requeues
  only dead-lettered rows and preserves their original event ID and payload.
- The feature is disabled by default. The outbox integration test uses
  PostgreSQL and Apache Kafka Testcontainers; the inbound price-update
  integration test continues to use Embedded Kafka. Both brokers are
  test-scoped and ephemeral. No broker, Kubernetes manifest, Terraform
  resource, image pin, or HTTP replay endpoint is added.

## Consequences

- The database update and publication intent commit atomically, while network
  delivery remains asynchronous.
- Stable IDs, version guards, bounded retries, leases, and replay make
  duplicate delivery and process restarts observable and recoverable.
- The dead-letter queue is a PostgreSQL state, not a Kafka dead-letter topic.
  Operational dashboards, retention cleanup, and an authenticated replay
  interface remain future work before any production use.
- A successful Testcontainers run verifies the outbox against a real local
  Kafka broker for the duration of the test; it does not establish a deployed
  broker, persistent topic retention, production ACLs, or cloud behavior.
- Disabling the feature stops new outbox writes and scheduled publication;
  existing rows remain available for later delivery or replay.
