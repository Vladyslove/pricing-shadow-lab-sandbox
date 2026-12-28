# ADR 0036: Enable Workflow SQS Through EKS Pod Identity

- Status: Accepted for the non-production lab; provisioning not applied

## Context

Phase 52 added an optional SQS publisher and consumer to the existing API
application. The EKS cluster and Pod Identity Agent are already present, but
read-only inventory found no workflow queue or application Pod Identity
association. The current API is an internal ClusterIP deployment in `pricing-dev`
and `pricing-stage`.

The workflow SQS integration is disabled by default. A deployment needs a
source queue, a redrive DLQ, least-privilege AWS credentials, and a reviewed
Terraform/GitOps path. AWS access was restored to account `780462501942` in
`eu-north-1`; this ADR does not authorize an apply or rollout.

## Decision

- Keep the publisher and consumer in the existing API Deployment for the first
  lab exercise. Do not add a separate worker Deployment.
- Create separate opt-in SQS Standard source queues and encrypted DLQs for dev
  and stage. Redrive each environment's queue after five receives, matching the
  workflow's bounded attempt count.
- Create separate IAM roles per environment. Each role is limited to
  `SendMessage`, `ReceiveMessage`, `DeleteMessage`, `ChangeMessageVisibility`,
  and `GetQueueAttributes` on that environment's source queue only. Trust EKS
  Pod Identity only for the `pricing-shadow-lab` service account in its matching
  namespace on the named cluster.
- Associate each role with the existing EKS Pod Identity Agent in its namespace.
  Add the named ServiceAccount to the base API manifests and allow only that
  namespace-scoped resource in the existing Argo CD AppProject.
- Keep `PRICING_WORKFLOW_SQS_ENABLED=false` in both environments. Store the
  non-secret queue URL in the ConfigMaps, but do not enable polling until the
  queues and associations have been provisioned and verified.
- Add Terraform workflow inputs to opt into SQS resources and separately
  confirm their deletion. Extend bootstrap permissions with an additive,
  resource-scoped policy for the new queue, role, and Pod Identity association.
- Do not provision resources, update Terraform state, run a remote plan/apply,
  push images, or sync Argo CD in this phase.

## Consequences

- The first deployment reuses existing EKS compute and avoids introducing a
  second runtime or scaling boundary. Every API replica can poll within its
  environment; PostgreSQL leases and event inbox idempotency coordinate
  duplicate work.
- Separate dev/stage queues prevent one environment's API pods from consuming
  work whose execution/outbox data exists only in the other environment's
  database. Separate IAM roles restrict each namespace to its own queue.
- The app role cannot read or purge the DLQ. SQS redrive and PostgreSQL outbox
  dead-letter/replay remain separate operational surfaces.
- The queue and DLQ have no live cost until provisioned. SQS request volume,
  retention, EKS runtime behavior, and end-to-end CloudWatch metrics are not
  measured here.
- The bootstrap policy update is a prerequisite before GitHub's protected
  Terraform apply role can manage these resources. Its own policy change must
  be reviewed separately.
- The integration remains disabled until an operator verifies the target
  account, queue URLs, Pod Identity associations, and deployment plan.

## Evidence

- `src/main/java/com/lab/pricing/workflow/WorkflowSqsConsumer.java`
- `src/main/java/com/lab/pricing/workflow/WorkflowSqsOutboxPublisher.java`
- `terraform/aws-foundation/main.tf`
- `terraform/bootstrap/main.tf`
- `k8s/base/application/pricing-shadow-lab-service-account.yaml`
- `k8s/overlays/dev/api/config-map.yaml`
- `k8s/overlays/stage/api/config-map.yaml`
- `docs/runbooks/workflow-sqs-eks.md`
