# ADR 0030: Persist Tenant-Scoped Workflow Submissions and Outbox Intent

- Status: Accepted

## Context

`workflow-core` defines transport-neutral lifecycle rules but was previously an
in-memory model. The roadmap calls for durable submission, tenant-scoped
idempotency, payload fingerprints, concurrency control, and failure-window
tests before adding a worker or transport adapter.

The persistence service has PostgreSQL and is exposed through an internal
Kubernetes `ClusterIP` Service. It has no application-level authentication.
This lab needs tenant-scoped data behavior, but must not describe a
caller-supplied tenant ID as an authenticated identity.

## Decision

- Add `POST /api/workflows` with a versioned JSON envelope containing
  `tenantId`, `idempotencyKey`, `workflowType`, `schemaVersion`, and an object
  `payload`. Workflow type is a stable uppercase identifier; schema version
  must be positive and tenant/idempotency identifiers are bounded.
- Compute SHA-256 over canonical JSON containing workflow type, schema version,
  and payload. Canonicalization sorts object keys and preserves array order.
- Enforce a unique `(tenant_id, idempotency_key)` key in PostgreSQL. A repeated
  request with the same fingerprint returns the existing execution; changed
  content returns `409 Conflict`. The same key is independent across tenants.
- Persist an `ACCEPTED` execution and one `WORKFLOW_ACCEPTED` outbox event in
  the same transaction. Use the workflow-core invariants and a bounded default
  of five attempts.
- Add `GET /api/workflows/{executionId}?tenantId=...`; return `404` for an
  unknown execution or tenant mismatch.
- Keep the API internal-only. `tenantId` is caller-supplied scope, not
  authorization. Before public exposure, derive tenant identity from a
  verified authentication principal.
- Do not add a worker, Kafka/SQS publisher, retry scheduler, EKS resource, or
  authentication mechanism in this phase.

## Consequences

- Concurrent duplicate submissions converge on one stored execution and one
  outbox event; an outbox insert failure rolls back the execution.
- The outbox is durable intent only. Executions remain `ACCEPTED` until a
  later worker/transport phase defines processing and state transitions.
- The current internal boundary is not a multi-tenant security boundary.
  Public exposure requires authentication, authorization, and tenant-claim
  enforcement first.
- Outbox delivery, operational metrics, retention, replay, payload-size limits,
  and workload-specific SLOs remain future decisions.

## Evidence

- `workflow-core/src/main/java/com/lab/platform/workflow/WorkflowExecution.java`
- `src/main/java/com/lab/pricing/workflow/WorkflowSubmissionService.java`
- `src/main/resources/db/migration/V6__create_durable_workflow_storage.sql`
- `src/test/java/com/lab/pricing/workflow/WorkflowApiIntegrationTest.java`
