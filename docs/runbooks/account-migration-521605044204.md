# Staged Migration to AWS Account 521605044204

## Status

This is a preparation-only migration. The existing active dev and stage Argo CD
Applications still use the `780462501942` ECR registry and the original
`k8s/overlays/dev` and `k8s/overlays/stage` paths. The `migration-521605044204`
overlays are not referenced by Argo CD and must not be applied until the target
account is provisioned and its images are published.

The user selected account `521605044204` as the replacement target. A read-only
inventory on 2026-12-28 found no EKS clusters in `eu-north-1`, no
`pricing-lab/pricing-shadow-lab` ECR repository, no matching project IAM roles,
and no S3 bucket whose name contains `pricing` or `terraform`. Account
`780462501942` could not be inspected with the current credentials; its live
resource state is unknown.

## Safe cutover prerequisites

Do not change the active Argo CD Application paths or dev/stage image pins until
all target prerequisites are verified:

1. Authenticate specifically to account `521605044204` and verify it with
   `aws sts get-caller-identity`. Confirm `eu-north-1` is the intended region.
2. Bootstrap account-scoped GitHub OIDC roles and a new Terraform state bucket
   using the existing bootstrap root. Use a fresh target-account state; do not
   migrate or overwrite state from account `780462501942`.
3. Configure the repository's Terraform and ECR push variables from the new
   account outputs. Do not store credentials in repository variables or files.
4. Create the target ECR repository and publish both immutable service images.
   The migration overlays inherit the existing immutable tags; those tags must
   exist in the target repository before Kubernetes is asked to pull them.
5. Provision and verify the target EKS cluster, namespaces, PostgreSQL, secrets,
   Argo CD access, and independent dev/stage Applications.
6. Review the exact Terraform plan and obtain separate operator authorization
   before any apply. Validate target identity and account ID again immediately
   before applying.
7. Only after target workloads are healthy should a separately reviewed cutover
   repoint active Argo Applications. Keep the old account untouched until the
   new environment and its data have been verified.

The migration overlays can be rendered locally without AWS access:

```powershell
kubectl kustomize k8s/overlays/migration-521605044204/dev
kubectl kustomize k8s/overlays/migration-521605044204/stage
```

Rendering is not deployment. Do not run `kubectl apply`, `terraform apply`, or
the image-publishing workflow as part of this preparation-only phase.
