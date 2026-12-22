# Cloud Deployment and Observability Plan

## Status and scope

This is a forward-looking plan for a non-production learning environment. It
does not claim a live AWS deployment or production operating experience. The
repository contains examples and test coverage; cloud provisioning is an
explicit, operator-controlled activity.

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
- `terraform/aws-foundation` defines a private ECR repository and an optional,
  main-branch-scoped GitHub Actions role. The role is disabled by default and
  expects an existing account-level GitHub OIDC provider.
- The optional EKS resource creates a private Kubernetes control plane only.
  It does not create worker nodes, an ingress path, or a VPC.
- `terraform/aurora` expects an existing VPC and private subnets. Its current
  Serverless v2 minimum capacity is 0.5 ACU; review this setting and regional
  pricing before considering a deployment.
- The application requires PostgreSQL. Kafka ingestion and OTLP export are
  disabled by default.
- The `dev` and `stage` Kustomize overlays and Argo CD Application examples are
  declarative manifests. Their presence does not mean they have been applied
  to a live cluster.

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

### 3. Kubernetes runtime and database

The target GitOps exercise uses EKS because it demonstrates Kubernetes and
Argo CD. Before provisioning, extend the current foundation plan to cover
worker capacity, cluster networking, ingress, and required access controls.
The current Terraform module alone is not a runnable application platform.

Decide how the application will reach PostgreSQL before deploying it. The
existing Aurora module requires existing private networking and has a
non-zero minimum capacity. Calculate the complete regional cost, including
compute, storage, backups, networking, public IPv4 addresses, load balancing,
logs, and data transfer. Do not expose a database publicly for convenience.

App Runner can be evaluated as a simpler alternative when the objective is only
to obtain an application URL. It does not replace the EKS/Argo CD exercise.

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

### 5. Datadog telemetry

Use a Datadog account and site selected for the exercise. Review trial terms,
enabled products, ingestion and retention settings, and billing before sending
telemetry.

Start with a small volume of OTLP traces and metrics. Keep exporters disabled
until endpoints and secrets are configured explicitly. Do not enable log
forwarding by default; avoid high-cardinality metric attributes and review
Datadog Usage after the initial test. Store API keys only in an approved local
secret store or AWS Secrets Manager, never in source control, container images,
or workflow files.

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

## References

- [AWS ECR pricing](https://aws.amazon.com/ecr/pricing/)
- [AWS EKS pricing](https://aws.amazon.com/eks/pricing/)
- [AWS Aurora pricing](https://aws.amazon.com/rds/aurora/pricing/)
- [AWS VPC pricing](https://aws.amazon.com/vpc/pricing/)
- [AWS Pricing Calculator](https://calculator.aws/)
- [AWS Free Tier and credits](https://aws.amazon.com/free/)
- [Datadog pricing](https://www.datadoghq.com/pricing/list/)
