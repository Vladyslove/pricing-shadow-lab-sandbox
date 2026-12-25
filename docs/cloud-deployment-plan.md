# Cloud Deployment and Observability Plan

## Status and scope

This is a forward-looking plan for a non-production learning environment. It
does not claim a live AWS deployment or production operating experience. The
repository contains examples and test coverage; cloud provisioning is an
explicit, operator-controlled activity.

The current cloud effort is not tied to a client, interview, or pricing
marketplace. Pricing is one domain example; the cloud exercises can deploy
different integration/workflow workloads without changing the AWS delivery
foundation.

The plan is designed to demonstrate:

- Publishing immutable application images to private Amazon ECR from GitHub
  Actions using short-lived GitHub OIDC credentials.
- Deploying Kubernetes manifests through Argo CD with separate development and
  staging promotion paths.
- Connecting optional OpenTelemetry traces and metrics to Datadog without
  storing credentials in source control.
- Reviewing service costs, limiting the lifetime of disposable environments,
  and verifying teardown.

## Current repository baseline

- `.github/workflows/publish-image.yml` publishes commit-SHA-tagged images to
  ECR. It expects repository variables for the AWS Region, role ARN, and ECR
  repository.
- `.github/workflows/terraform-deploy.yml` validates Terraform changes on pull
  requests. A manually dispatched run on `main` validates, creates a saved
  plan, displays its resource actions, and waits for approval before applying
  that exact plan.
- `terraform/bootstrap` defines the one-time remote-state bucket, GitHub OIDC
  provider, and separate plan/apply roles. Its first apply requires an existing
  operator AWS session; GitHub cannot create the OIDC trust it needs to
  authenticate itself.
- `terraform/aws-foundation` defines a private ECR repository and an optional,
  main-branch-scoped GitHub Actions role. The role is disabled by default and
  expects the account-level GitHub OIDC provider created by the bootstrap.
  The foundation state uses an S3 backend with native lock files.
- The optional EKS resource creates a private Kubernetes control plane only.
  It does not create worker nodes, an ingress path, or a VPC.
- `terraform/aurora` expects an existing VPC and private subnets. Its current
  Serverless v2 minimum capacity is 0.5 ACU; review this setting and regional
  pricing before considering a deployment.
- The application requires PostgreSQL. Kafka ingestion and OTLP export are
  disabled by default. `workflow-core` is a framework-independent lifecycle
  model and does not yet have a persisted API or worker.
- The `dev` and `stage` Kustomize overlays and Argo CD Application examples are
  declarative manifests. Their presence does not mean they have been applied
  to a live cluster.

## Terraform Plan and Apply in GitHub Actions

The workflow separates untrusted pull-request validation from AWS-authenticated
deployment:

- Pull requests run `terraform fmt`, `validate`, and mocked `terraform test`
  checks without AWS credentials.
- A `workflow_dispatch` from `main` runs validation and a Terraform plan using
  the dedicated plan role. The workflow summary lists each changed resource and
  action (`create`, `update`, `delete`, or replacement); the full plan is also
  available in the job log and a one-day artifact. Terraform plan files may
  contain sensitive state values; keep artifact access limited to repository
  collaborators and do not download or share them unnecessarily.
- The apply job is protected by the `aws-terraform-apply` GitHub Environment.
  Configure that environment with `main` as its allowed branch and yourself as
  the required reviewer before dispatching the workflow. Review the plan, then
  approve the deployment. The job downloads and applies the exact saved plan;
  it does not calculate a new one.
- The bootstrap plan/apply roles trust only their matching GitHub Environments.
  The plan role can read the foundation resources and write only the S3 state
  lock. The apply role can change the ECR foundation and its image-publishing
  role. EKS and Aurora are outside this first permission scope.

### One-time bootstrap and state migration

The bootstrap cannot run through GitHub Actions on its first execution because
no GitHub OIDC provider or trusted role exists yet. Review its plan and apply it
once with the operator's short-lived AWS CLI profile:

```powershell
$env:AWS_PROFILE = "pricing-lab"
$env:AWS_REGION = "eu-north-1"
$expectedAccountId = Read-Host "Expected AWS Account ID from project settings"
terraform -chdir=terraform/bootstrap init -reconfigure -backend=false -input=false
terraform -chdir=terraform/bootstrap test
$githubRepository = "Vladyslove/pricing-shadow-lab-sandbox"
$githubIdentity = gh api --hostname github.com "repos/$githubRepository" `
  --jq '{id, owner_id: .owner.id}' | ConvertFrom-Json
terraform -chdir=terraform/bootstrap plan `
  -var="aws_region=$env:AWS_REGION" `
  -var="expected_account_id=$expectedAccountId" `
  -var="github_repository_id=$($githubIdentity.id)" `
  -var="github_repository_owner_id=$($githubIdentity.owner_id)" `
  -out=.terraform/bootstrap.tfplan
terraform -chdir=terraform/bootstrap show -no-color .terraform/bootstrap.tfplan
terraform -chdir=terraform/bootstrap apply -input=false .terraform/bootstrap.tfplan
```

Inspect the planned S3 bucket, OIDC provider, and two IAM roles before applying.
Do not use `-auto-approve`. Keep the bootstrap module's local state file
`terraform/bootstrap/terraform.tfstate` private and backed up; it is ignored by
Git and is not stored in the shared bucket. After bootstrap creates the bucket,
migrate the existing foundation state to `foundation/terraform.tfstate`:

```powershell
$stateBucket = terraform -chdir=terraform/bootstrap output -raw terraform_state_bucket_name
terraform -chdir=terraform/aws-foundation init -migrate-state `
  -backend-config="bucket=$stateBucket" `
  -backend-config="key=foundation/terraform.tfstate" `
  -backend-config="region=$env:AWS_REGION" `
  -backend-config="encrypt=true" `
  -backend-config="use_lockfile=true"
```

Confirm the foundation state migration when Terraform prompts. Verify
`terraform state list` in both modules. This migration preserves the
already-created ECR resources; do not start a fresh remote state or discard the
local state copies until the S3 state has been verified.

Configure these non-secret GitHub repository variables from the bootstrap and
foundation outputs:

| Variable | Value |
| --- | --- |
| `AWS_REGION` | `eu-north-1` |
| `TF_STATE_BUCKET` | Bootstrap output `terraform_state_bucket_name` |
| `AWS_TERRAFORM_PLAN_ROLE_ARN` | Bootstrap output `terraform_plan_role_arn` |
| `AWS_TERRAFORM_APPLY_ROLE_ARN` | Bootstrap output `terraform_apply_role_arn` |
| `AWS_GITHUB_OIDC_PROVIDER_ARN` | Bootstrap output `github_oidc_provider_arn` |
| `AWS_GITHUB_REPOSITORY_OWNER_ID` | GitHub owner ID returned by the repository API |
| `AWS_GITHUB_REPOSITORY_ID` | GitHub repository ID returned by the repository API |
| `AWS_ECR_PUSH_ROLE_ARN` | Foundation output `github_actions_role_arn` |
| `ECR_REPOSITORY` | Foundation output `ecr_repository_url` |

GitHub repositories created after July 15, 2026 use immutable owner/repository
IDs in OIDC `sub` claims. The bootstrap and publisher role trust policies use
those IDs; do not replace them with only the human-readable repository name.

Create the `aws-terraform-plan` and `aws-terraform-apply` GitHub Environments and
restrict both to `main`. Configure a required reviewer for
`aws-terraform-apply` and do not enable a rule that prevents the only reviewer
from approving. An environment without a required reviewer does not pause the
apply job. After bootstrap and state migration, run **Actions → Terraform
validate, plan, and apply → Run workflow → main**. Review the resource action
table and full plan first; the apply job then pauses at the environment gate.

The plan/apply workflow currently targets only `terraform/aws-foundation`.
Adding Aurora, EKS, networking, or other services requires a reviewed extension
of the role policies and cost controls before those modules are included.

## Delivery sequence

### 1. Account, project, and access

Create and configure the AWS account and project through the AWS console. Select
the intended Region and verify that required services are available there.
Confirm the account plan, credit eligibility and expiry, billing contacts, and
the expected cost after any credits expire.

Configure billing alerts before provisioning. Alerts are notifications, not
hard spending limits. A local AWS CLI profile is optional for operator-driven
tasks. Do not create long-lived access keys for CI; use the repository-scoped
OIDC role when it is deliberately enabled.

### 2. Image registry and CI publishing

Use private ECR as the primary registry because the repository already has an
ECR publishing workflow and AWS OIDC design. Keep image tags immutable and
retain only the required number of images with a lifecycle policy.

Before enabling publishing:

1. Review the Terraform plan and confirm the account, Region, repository name,
   and OIDC trust subject.
2. Verify that the role can publish only to the intended ECR repository and
   only from the approved branch.
3. Configure the required GitHub repository variables without adding
   credentials to GitHub variables or source files.
4. Run the workflow from the approved branch and verify the image digest and
   commit-SHA tag in ECR.

### 3. Choose the smallest runtime for the exercise

For routine API/workflow experiments, start with local containers. Use ECS
Fargate or App Runner when the goal is only to expose a small service endpoint.
Choose EKS only for an explicit Kubernetes/Argo CD exercise. Before provisioning
EKS, extend the current foundation plan to cover worker capacity, cluster
networking, ingress, and required access controls. The current Terraform module
alone is not a runnable application platform.

Decide how the application will reach PostgreSQL before deploying it. The
existing Aurora module requires existing private networking and has a
non-zero minimum capacity. Calculate the complete regional cost, including
compute, storage, backups, networking, public IPv4 addresses, load balancing,
logs, and data transfer. Do not expose a database publicly for convenience.

App Runner can be evaluated as a simpler alternative when the objective is only
to obtain an application URL. It does not replace the EKS/Argo CD exercise.
For queue-driven exercises, compare SQS for independent work delivery, DynamoDB
for a low-operations key/value or idempotency store, and SNS for fan-out. Add
only the resource the workload needs; these services do not require a separate
microservice.

### 4. Argo CD and GitOps promotion

Install Argo CD into the disposable EKS environment and connect it to this
repository. Promote immutable image references through reviewed Git changes:

- Development may use automated synchronization after validation.
- Staging requires an explicit promotion and synchronization step.
- Rollback is performed by reverting the Git change to a previously verified
  image reference and reconciling the application.

Keep application secrets outside Git. Configure the required external secret
provider and cluster identity before applying the overlays. Confirm that
health probes, resource requests, and readiness behavior match the runtime
configuration.

### 5. Vendor-neutral observability

Keep application instrumentation on Micrometer and OpenTelemetry. Select the
backend per exercise rather than coupling domain code to one SaaS product.

Grafana Cloud Free is the recommended first hosted dashboard/OTLP exercise;
New Relic Free is a valid comparison. Datadog remains an optional product
comparison, not the default deployment. Review current quotas, retention,
account eligibility, and billing before exporting telemetry.

Start with a small volume of traces and metrics. Keep exporters disabled until
endpoints and secrets are configured explicitly. Do not enable log forwarding
by default; avoid high-cardinality tenant/workflow identifiers and review
provider usage after the initial test. Store API keys only in an approved local
secret store or AWS Secrets Manager, never in source control, container images,
or workflow files. CloudWatch remains useful for AWS-native infrastructure
signals; set log retention deliberately.

### 6. Cost and operational controls

Before each cloud deployment:

- Produce a region-specific estimate for the complete architecture, not only
  the primary service.
- Verify the active account plan, credit balance, eligible services, and
  expiration date. Treat credits as temporary funding, not as a recurring
  budget or a spending cap.
- Set billing alerts and identify which resources continue to incur charges
  when the application has no traffic.
- Record the deployment owner, intended lifetime, required data retention, and
  teardown procedure.
- Require a human review of Terraform plans and explicit approval before any
  cloud apply, account-plan upgrade, or paid-service activation.

The deployment workflow must not provision AWS resources automatically.
Terraform tests use mocked providers and do not replace a real plan review.

## Teardown and verification

After the exercise:

1. Stop or delete the EKS cluster and worker capacity when they are no longer
   needed.
2. Delete temporary database and networking resources only after confirming
   whether data or snapshots must be retained.
3. Remove unused public IP addresses, load balancers, NAT gateways, and
   temporary log groups.
4. Retain only required ECR images and verify lifecycle cleanup.
5. Review AWS billing and Datadog usage after teardown.
6. Confirm that no credentials, Terraform state, or generated plans were
   committed.

The exercise is complete when the selected immutable image is reconciled by
Argo CD, application health and database connectivity are verified, optional
telemetry is visible within approved account settings, and disposable
infrastructure has been removed or its ongoing cost explicitly accepted.

For the current platform direction, workflow roadmap, observability comparison,
and region-sensitive cost caveats, see
[`platform-evolution.md`](platform-evolution.md).

## References

- [AWS ECR pricing](https://aws.amazon.com/ecr/pricing/)
- [AWS EKS pricing](https://aws.amazon.com/eks/pricing/)
- [AWS Aurora pricing](https://aws.amazon.com/rds/aurora/pricing/)
- [AWS VPC pricing](https://aws.amazon.com/vpc/pricing/)
- [AWS Pricing Calculator](https://calculator.aws/)
- [AWS Free Tier and credits](https://aws.amazon.com/free/)
- [Datadog pricing](https://www.datadoghq.com/pricing/list/)
