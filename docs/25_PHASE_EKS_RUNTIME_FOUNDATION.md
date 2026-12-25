# Phase 25 - Short-Lived EKS Runtime Foundation

## Tests-only commit

- Commit: `9603f57 test: define short-lived EKS deployment guardrails`.
- `terraform -chdir=terraform/aws-foundation test -no-color`:
  **expected red**, **FAILED, 8.5 s**. The assertions referenced the EKS node
  group and public route table that were not implemented yet.
- `terraform -chdir=terraform/bootstrap test -no-color`:
  **expected red**, **FAILED, 19.6 s**. The Terraform Apply role did not yet
  have the EKS and VPC actions required by the foundation.
- `.\gradlew :test --tests
  com.lab.pricing.architecture.TerraformGithubActionsWorkflowTest --rerun-tasks
  --console=plain`: **expected red**, **FAILED, 35.4 s**. The workflow did not
  yet expose the EKS enable/destroy inputs and admin variables.
- Pre-commit hook:
  `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest` -
  **BUILD SUCCESSFUL, 30 s**.

## Implementation commit

- Commit: this commit, `feat: add short-lived EKS runtime foundation`.
- Adds a dedicated VPC with two public subnets, no NAT gateway, an EKS cluster
  with public API access limited to an operator `/32`, private endpoint access
  for nodes, one `t3.medium` x86 node group, and an explicit EKS admin access
  entry. EKS remains disabled by default.
- Adds a manual workflow toggle to create or destroy EKS. A destroy plan is
  blocked unless `allow_eks_destroy=true` is explicitly selected.
- The standard EKS control plane is about `$73/month` for one cluster; the node,
  volumes, public IPv4, and usage add more. Credits apply only to eligible
  billing and are not a spending cap. The demo must be destroyed after review.
- Extends Bootstrap Plan/Apply policies for read-only EC2/EKS inspection and
  region/resource-scoped VPC/EKS/KMS/IAM actions. The existing Terraform
  Apply role cannot expand its own policy; the Bootstrap policy update needs a
  separately reviewed local plan and Apply.
- `terraform fmt -check -recursive`: **passed, 0.5 s**.
- `terraform -chdir=terraform/aws-foundation validate -no-color`:
  **passed, 28.5 s**.
- `terraform -chdir=terraform/aws-foundation test -no-color`:
  **passed, 3/3 tests, 27.0 s**.
- `terraform -chdir=terraform/bootstrap validate -no-color`:
  **passed, 29.7 s**.
- `terraform -chdir=terraform/bootstrap test -no-color`:
  **passed, 5/5 tests, 27.3 s**.
- `.\gradlew :test --tests
  com.lab.pricing.architecture.TerraformGithubActionsWorkflowTest --rerun-tasks
  --console=plain`: **passed, 51.9 s**; JaCoCo report ran as a test
  finalizer. SpotBugs and root coverage verification were not run.
- `.\gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest --console=plain`
  - **BUILD SUCCESSFUL, 32.5 s**.
- GitHub PR validation and dependency submission: pending. No Bootstrap Apply,
  EKS Plan, or AWS Apply has run; no EKS resources have been created.
- Before the first EKS Plan, set `AWS_EKS_ADMIN_CIDR` and
  `AWS_EKS_ADMIN_ROLE_ARN`, then apply the reviewed Bootstrap policy update.
  Argo CD, dev/stage namespaces, and PostgreSQL workloads are the next phase;
  they are not provisioned by this change. Keep the demo short-lived and use
  the explicit destroy confirmation after validation.
