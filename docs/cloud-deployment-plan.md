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
- Sending optional OpenTelemetry metrics to Grafana Cloud through an external
  authorization Secret.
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
  authenticate itself. The bootstrap root uses local state for that first
  apply, then migrates it to the versioned S3 bucket under
  `bootstrap/terraform.tfstate`.
- `terraform/aws-foundation` defines private ECR, the main-branch-scoped image
  publisher role, and an optional short-lived EKS demo runtime. When enabled,
  the EKS option creates a dedicated VPC, two public subnets, an
  IP-allowlisted cluster endpoint, and one bounded x86 node group without NAT
  or a public application load balancer. EKS remains disabled by default.
- The foundation ECR lifecycle policy keeps the ten newest tagged images and
  three untagged images using separate selection rules.
- EKS admin access requires an IAM role ARN and the operator's public IPv4
  `/32` as repository variables. The application stays private and is accessed
  with `kubectl port-forward`.
- The foundation state uses the S3 backend with native lock files. Its
  Terraform Plan/Apply roles need a one-time permission update through the
  local bootstrap state before they can manage VPC and EKS resources.
- The bootstrap state has its own S3 key, separate from the foundation state.
  After the bucket exists, configure the S3 backend and run
  `terraform init -migrate-state -force-copy` with `key=bootstrap/terraform.tfstate`,
  `encrypt=true`, and `use_lockfile=true`. Keep the ignored local backup until
  the remote state has been verified with `terraform state list`.
- The GitHub Plan/Apply workflow still targets only `aws-foundation`; the
  bootstrap module is validated with `-backend=false` and is not applied by that
  workflow.
- Optional workflow SQS infrastructure is now defined in `aws-foundation` but
  remains disabled unless the manual workflow is dispatched with
  `enable_eks=true` and `enable_workflow_sqs=true`. Each environment gets its
  own source queue, DLQ, Pod Identity role, and role association for the
  existing EKS API Deployment. The app ConfigMaps keep
  `PRICING_WORKFLOW_SQS_ENABLED=false`.
- The Terraform Apply role needs the additional SQS/Pod Identity permissions
  from the bootstrap root before it can manage these resources. Review and
  separately apply that bootstrap policy change first; the Apply role cannot
  expand its own permissions.
- Queue deletion requires the separate `allow_workflow_sqs_destroy=true`
  confirmation. Inspect the exact saved Terraform plan before approving any
  change. The workflow SQS resources and app configuration in this repository
  have not been applied or enabled; see
  [`docs/runbooks/workflow-sqs-eks.md`](runbooks/workflow-sqs-eks.md).
- `terraform/aurora` expects an existing VPC and private subnets. Its current
  Serverless v2 minimum capacity is 0.5 ACU; review this setting and regional
  pricing before considering a deployment.
- The application requires PostgreSQL. Kafka ingestion and OTLP export are
  disabled by default. `workflow-core` is a framework-independent lifecycle
  model and does not yet have a persisted API or worker.
- The `dev` and `stage` Kustomize overlays and Argo CD Application examples are
  declarative manifests. Their presence does not mean they have been applied
  to a live cluster.
- The selected demo topology is one EKS cluster with `dev` and `stage`
  namespaces, no public application load balancer, self-managed Argo CD, and
  one PostgreSQL StatefulSet/PVC per namespace. The current application is
  deployed first; extracting a workflow worker is a later phase.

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
- Select `enable_eks=true` only for the short-lived demo. To tear it down,
  select `enable_eks=false` and explicitly set `allow_eks_destroy=true`; the
  workflow rejects an EKS deletion plan unless that confirmation is selected.
- The apply job is protected by the `aws-terraform-apply` GitHub Environment.
  Configure that environment with `main` as its allowed branch and yourself as
  the required reviewer before dispatching the workflow. Review the plan, then
  approve the deployment. The job downloads and applies the exact saved plan;
  it does not calculate a new one.
- The bootstrap plan/apply roles trust only their matching GitHub Environments.
  The plan role can read the foundation resources and write only the S3 state
  lock. The apply role can change the ECR foundation and its image-publishing
  role. EKS/VPC permissions are added as a reviewed extension; Aurora remains
  outside the current permission scope.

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
| `AWS_EKS_ADMIN_CIDR` | The operator's current public IPv4 address with `/32` |
| `AWS_EKS_ADMIN_ROLE_ARN` | Existing IAM role ARN, not an STS assumed-role session ARN |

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

Before enabling EKS, update the local bootstrap state with a reviewed plan so
the GitHub Plan role can inspect EC2/EKS and the Apply role can manage only the
named EKS demo resources. The GitHub Apply role cannot expand its own policy.
Use the `pricing-lab` AWS profile after re-authentication:

```powershell
$env:AWS_PROFILE = "pricing-lab"
$env:AWS_REGION = "eu-north-1"
aws login --region $env:AWS_REGION --profile $env:AWS_PROFILE
$expectedAccountId = Read-Host "Expected AWS Account ID from project settings"
$githubRepository = "Vladyslove/pricing-shadow-lab-sandbox"
$githubIdentity = gh api --hostname github.com "repos/$githubRepository" `
  --jq '{id, owner_id: .owner.id}' | ConvertFrom-Json
terraform -chdir=terraform/bootstrap init -reconfigure -backend=false -input=false
terraform -chdir=terraform/bootstrap test
terraform -chdir=terraform/bootstrap plan `
  -var="aws_region=$env:AWS_REGION" `
  -var="expected_account_id=$expectedAccountId" `
  -var="github_repository_id=$($githubIdentity.id)" `
  -var="github_repository_owner_id=$($githubIdentity.owner_id)" `
  -out=.terraform/eks-roles.tfplan
terraform -chdir=terraform/bootstrap show -no-color .terraform/eks-roles.tfplan
terraform -chdir=terraform/bootstrap apply -input=false .terraform/eks-roles.tfplan
```

Only apply after confirming the plan changes the existing Terraform role
policies as intended. Then set the two EKS admin repository variables, dispatch
the workflow with `enable_eks=true`, and review the EKS/VPC resource plan.
Keep `allow_eks_destroy=false` while creating the demo. To tear down after the
exercise, dispatch with `enable_eks=false` and `allow_eks_destroy=true`; inspect
the deletion plan before approving it.

The current plan/apply workflow still targets `terraform/aws-foundation`.
The EKS phase provides one fixed-size node group and the EBS CSI and EKS Pod
Identity managed add-ons. It does not install Argo CD, PostgreSQL, ingress, or
application workloads. Those are later phases. `dev` and `stage` are namespaces
in one cluster, so the control-plane charge is paid once. Self-managed Argo CD
avoids separate EKS Capabilities charges.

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
EKS, review the one-cluster, one-node foundation plan and the `/32` API
allowlist. This demo uses public subnets for outbound access without a NAT
Gateway, but exposes no application endpoint; use `kubectl port-forward`.
The fixed single-node group is for a low-load lab, not a highly available
platform.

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

For the current one-off EKS exercise, PostgreSQL credentials are provisioned
manually as namespace Secrets and are not committed to Git. This is a bootstrap
step, not automated secret rotation. The ExternalSecret templates remain
inactive until External Secrets Operator and its scoped AWS identity are
installed.

### 5. Vendor-neutral observability

Keep application instrumentation on Micrometer and OpenTelemetry. Select the
backend per exercise rather than coupling domain code to one SaaS product.

Grafana Cloud Free is selected for the metrics-only hosted exercise. Keep
export disabled until the endpoint and authorization Secret are configured.
Do not add another hosted backend without a measured need and a new decision.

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
- EKS control-plane pricing is $0.10 per cluster-hour under standard support
  and $0.60 under extended support. The default Kubernetes version is 1.37,
  currently in standard support through 2027-12-01; verify its lifecycle before
  provisioning. Worker nodes, EBS, public IPv4, logs, and data transfer are
  additional.
- The `eu-north-1` EKS foundation baseline for 168 hours is about $25.51:
  $16.80 control plane, $7.26 for one `t3.medium`, $0.84 for one public IPv4,
  $0.38 for a 20 GiB gp3 volume, and $0.23 for one KMS key. It excludes
  cross-AZ traffic, internet transfer, future database volumes, and other
  variable usage; it is an estimate, not a hard spending cap.
- Promotional credits apply only to eligible charges and are not a per-resource
  budget or a spending cap.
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
5. Review AWS billing and Grafana Cloud usage after teardown.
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
- [EKS Kubernetes version lifecycle][eks-lifecycle]
- [AWS Aurora pricing](https://aws.amazon.com/rds/aurora/pricing/)
- [AWS VPC pricing](https://aws.amazon.com/vpc/pricing/)
- [AWS Pricing Calculator](https://calculator.aws/)

[eks-lifecycle]: https://docs.aws.amazon.com/eks/latest/userguide/kubernetes-versions.html
- [AWS Free Tier and credits](https://aws.amazon.com/free/)
