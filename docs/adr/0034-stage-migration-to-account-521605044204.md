# ADR 0034: Stage a Migration to AWS Account 521605044204

- Status: Accepted target; migration and cutover not authorized

## Context

The project manifests pin dev and stage images to the ECR registry in account
`780462501942`. The current AWS CLI login profile resolves to root in account
`521605044204`, and IAM sign-in to `780462501942` has failed. A read-only
Organizations query confirmed that `521605044204` is not a member of an AWS
Organization, so no centralized Organization access path from that account was
found.

A read-only inventory of `521605044204` in `eu-north-1` found no EKS cluster,
project ECR repository, matching project IAM role, or project-named Terraform
state bucket. The live state of account `780462501942` could not be inspected;
its deployed workloads may still be operating.

## Decision

- Use the already accessible account `521605044204` as the intended replacement
  target, rather than create a third account.
- Add dormant dev/stage migration overlays that change only the ECR registry
  account and inherit the current immutable image tags.
- Keep all active Argo CD Applications and active dev/stage overlays pointed at
  account `780462501942` until target ECR images, infrastructure, and workloads
  are verified.
- Do not provision resources, push images, migrate Terraform state, change
  GitHub variables, or deploy as part of this preparation-only change.
- Create fresh target-account Terraform state. Do not copy or migrate the
  inaccessible account's state without inspecting and explicitly authorizing a
  state migration.

## Consequences

- The repository remains safe to merge without making active workloads pull
  from an empty target ECR repository.
- Account `521605044204` is not yet a running replacement environment. Target
  EKS, ECR, GitHub OIDC roles, Terraform state, PostgreSQL, secrets, and Argo CD
  must be prepared and verified before cutover.
- The status of existing resources and possible ongoing charges in
  `780462501942` remain unknown until access is restored.
- Terraform apply, ECR image publishing, and Argo cutover each require explicit
  authorization after review of the target identity and exact change.

## Evidence

- `k8s/overlays/dev/api/kustomization.yaml`
- `k8s/overlays/stage/api/kustomization.yaml`
- `k8s/argocd/application-dev.yaml`
- `k8s/argocd/application-stage.yaml`
- `k8s/overlays/migration-521605044204/`
- `docs/runbooks/account-migration-521605044204.md`
