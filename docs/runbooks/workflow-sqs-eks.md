# Optional Workflow SQS on EKS

## Scope and live baseline

This runbook describes the opt-in IaC/GitOps path for the existing API
Deployment. It does not create resources or authorize Terraform Apply or Argo CD
sync. The current workflow SQS flag remains false in dev and stage.

The verified target is account `780462501942`, region `eu-north-1`. The existing
`pricing-lab-platform` EKS cluster is ACTIVE; the Pod Identity Agent is
installed. Read-only inspection found no workflow queues and no workflow app
Pod Identity association. Dev/stage applications were `Synced/Healthy` at
inspection time. Treat this as a point-in-time check, not a deployment
guarantee.

## Changes represented by this PR

- Terraform can opt into separate encrypted SQS Standard queues and 14-day
  DLQs for dev and stage. Each source queue uses a 60-second visibility timeout
  and redrives after five receives.
- Each environment has its own Pod Identity role, restricted to that
  environment's source queue send/receive/delete/change-visibility/read-
  attributes operations. Neither role can access the other environment's
  queue or either DLQ.
- Bootstrap owns the two fixed roles and managed permission policies. The
  GitHub Terraform Apply role can attach/detach only these exact policy ARNs;
  it cannot create roles, change role trust, write inline policies, or create
  new managed-policy versions.
- Both API namespaces use the same named Kubernetes ServiceAccount, each with
  an EKS Pod Identity association to its environment-specific role.
- The Terraform dispatch defaults to SQS disabled and requires a separate
  `allow_workflow_sqs_destroy=true` confirmation before plans that delete these
  resources can continue.
- GitOps ConfigMaps contain the expected queue URL, but
  `PRICING_WORKFLOW_SQS_ENABLED` remains `"false"`.

## Prerequisites before any future enablement

1. Reconfirm `aws sts get-caller-identity --profile pricing-lab` returns account
   `780462501942` and `eu-north-1` is the intended region.
2. Review the bootstrap plan: it creates fixed environment-specific app roles
   and managed policies, and attaches the constrained
   `terraform_apply_workflow_sqs` policy to the protected GitHub Terraform
   Apply role. Apply this bootstrap plan only under a separately authorized,
   trusted operator session. Save the resulting
   `workflow_sqs_role_arns` and `workflow_sqs_managed_policy_arns` outputs.
3. From `main`, run the protected Terraform plan with `enable_eks=true` and
   `enable_workflow_sqs=true`. Review every planned action; this is an existing
   state with an active cluster, so never use `enable_eks=false` as a default
   for routine plans.
4. Only after explicit authorization, approve the exact saved Terraform plan.
   Verify each queue's attributes/redrive target and both Pod Identity
   associations before continuing.
5. Keep the GitOps feature flag false until the queue and identity are verified.
   Enabling dev or stage requires a separate reviewed Git change and deployment
   approval. The stage Application remains manual-sync.

No commands in this runbook are executed by the PR verification workflow. The
GitHub PR workflow runs Terraform formatting, validation, and mocked tests
without AWS credentials. No live plan or apply was run for this change.
