# ADR 0032: Use SQS for Independent Workflow Delivery

- Status: Accepted for the internal learning workflow

## Context

Phase 50 introduced a generic workflow submission API and a PostgreSQL
transactional outbox. It intentionally did not deliver or execute work. The
first supported workflow is `PRICE_RECALCULATION`; one accepted execution is
one independent work item.

Kafka and Avro already support the price-update event stream. That flow uses
retained events and version-guarded upserts, but no Kafka broker is deployed.
The workflow outbox event is instead a command for one worker. The roadmap
identifies SQS as the managed queue option for independent work and Kafka as
the retained/replayable stream option.

There is no production traffic or measured SQS-versus-Kafka workload baseline.
This is a local/test adapter selection, not a cloud deployment decision.

## Decision

- Use SQS Standard for workflow work items. Keep Kafka/Avro for price-update
  events; do not route workflow jobs through Kafka.
- Keep SQS disabled by default. When enabled, a leased publisher sends the
  PostgreSQL outbox event with its stable event ID. SQS delivery is at-least-once
  and unordered.
- Support `PRICE_RECALCULATION` schema version 1 by calling the existing pricing
  engine. Persist the price result, mark the workflow `SUCCEEDED`, and insert
  the inbox event ID in one PostgreSQL transaction.
- On redelivery, the inbox event ID prevents duplicate persistence. The
  consumer acknowledges only after processing has committed.
- Retry handler failures with bounded exponential jitter and message visibility.
  After the workflow's five attempts, mark it `DEAD_LETTERED` and leave the
  message unacknowledged for the source queue's configured redrive policy.
  Configure an SQS Standard DLQ with `maxReceiveCount=5`; the DLQ retains the
  terminal message for inspection or operator-directed redrive.
- Outbox send failures use bounded retries and enter a PostgreSQL
  `DEAD_LETTERED` state. An internal replay service can requeue those rows.
  This database state is separate from the SQS DLQ.
- Use the AWS SDK default credential chain for real AWS configuration and an
  optional endpoint override for local emulators. No AWS resource, IAM role,
  Terraform module, Kubernetes setting, or live queue is provisioned here.

## Consequences

- SQS supplies independent-work visibility and redrive semantics without
  operating a Kafka broker for workflow jobs.
- Stable outbox event IDs, workflow row leases, and the database inbox make
  retries, crashes, and duplicate delivery safe for persisted price results.
- Queue creation, redrive policy, IAM permissions, retention, visibility
  timeout sizing, and cloud cost remain prerequisites for any non-local
  deployment. No live SQS usage or price was measured.
- Only `PRICE_RECALCULATION` has a handler. Unknown workflow types fail and
  eventually go to the configured DLQ; adding handlers requires their own
  contract and idempotency tests.
- `tenantId` remains caller-supplied scope, not authenticated identity. The API
  remains internal-only and the feature is off by default.

## Evidence

- `src/main/java/com/lab/pricing/workflow/WorkflowSqsOutboxPublisher.java`
- `src/main/java/com/lab/pricing/workflow/WorkflowSqsConsumer.java`
- `src/main/java/com/lab/pricing/workflow/WorkflowCompletionService.java`
- `src/main/resources/db/migration/V7__add_sqs_workflow_delivery.sql`
- `src/test/java/com/lab/pricing/workflow/WorkflowSqsDeliveryIntegrationTest.java`
