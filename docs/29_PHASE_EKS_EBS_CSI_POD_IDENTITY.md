# Phase 29 — EKS EBS CSI and Pod Identity

## Scope

Install the AWS-managed EKS Pod Identity Agent and EBS CSI add-ons through
Terraform. The CSI controller receives its permissions through an EKS Pod
Identity association and a dedicated IAM role; the permissions are not added
to the EC2 node role. This enables later PostgreSQL PersistentVolumeClaims
without a node-wide storage permission.

The change does not create a volume or claim. Existing PostgreSQL manifests
still use ephemeral `emptyDir`; persistent storage remains a separate workload
deployment change.

## Tests-only commit

- Commit `be5c1b85c74a8665fcc53ba24d133078c2434d94`:
  `test: define EBS CSI Pod Identity foundation`.
- `terraform -chdir=terraform/aws-foundation test -no-color`:
  **expected red**, exit 1; 2 passed, 1 failed, 11.17 s. The assertion
  referenced the not-yet-created EKS add-ons and dedicated driver role.
- `terraform -chdir=terraform/bootstrap test -no-color`:
  **expected red**, exit 1; 8 passed, 1 failed, 11.90 s. The scoped EKS add-on,
  Pod Identity, and dedicated role permissions were missing.
- `terraform fmt -check -recursive`: passed, 0.25 s.
- Pre-commit `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`:
  passed, 34 s.

## Implementation commit

- Commit: pending; `feat: install EBS CSI with EKS Pod Identity`.
- Adds managed add-ons for `eks-pod-identity-agent` and `aws-ebs-csi-driver`.
- Creates a dedicated role trusted by `pods.eks.amazonaws.com`, attaches only
  `AmazonEBSCSIDriverPolicy`, and associates it with
  `kube-system/ebs-csi-controller-sa`.
- Adds region/account/cluster-scoped Terraform Apply permissions. The EBS
  add-on role and operations use a separate inline IAM policy to keep each
  policy below IAM's 10,240-character inline limit.
- `terraform fmt -check -recursive`: passed, 0.38 s.
- `terraform -chdir=terraform/aws-foundation validate -no-color`:
  passed, 16.53 s.
- `terraform -chdir=terraform/aws-foundation test -no-color`:
  passed, 3/3, 13.19 s.
- `terraform -chdir=terraform/bootstrap validate -no-color`:
  passed, 16.33 s.
- `terraform -chdir=terraform/bootstrap test -no-color`:
  passed, 9/9, 13.52 s, including IAM policy size checks.
- `git diff --check`: passed, 0.12 s; changed files are English-only and all
  lines are at most 100 characters.
- `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`:
  passed, 39.86 s.
- `git diff --check`, English-only text, and 100-character line check: passed.
- GitHub CI, Bootstrap policy Apply, and EKS add-on Apply: pending.
- SpotBugs, JaCoCo report, and coverage verification are not applicable to
  this Terraform-only phase.

## Runtime state

EKS 1.37 and the `c7i-flex.large` node are active and Ready. The node type is
eligible under the account's AWS Free Plan but is billed at the published
regional on-demand rate before credits. No Argo CD Applications or database
PVCs have been installed by this phase.
