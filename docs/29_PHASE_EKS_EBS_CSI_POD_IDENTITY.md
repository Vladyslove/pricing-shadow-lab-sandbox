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

## Bootstrap policy sizing

An initial local Bootstrap Apply attempted to add the EKS add-on permissions as
a second inline policy. IAM rejected it because the combined inline policy
quota for the Terraform Apply role is 10,240 characters. The Plan role's
read-only policy update completed, but the add-on policy was not installed and
no EKS add-ons were created. The implementation now stores the scoped add-on
permissions in a separate customer-managed IAM policy attached to the Apply
role. This keeps the role's total inline-policy document size within AWS's
10,240-character quota.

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
  add-on role and operations use a separate customer-managed IAM policy because
  IAM's 10,240-character inline limit applies to the role's combined inline
  policies.
- `terraform fmt -check -recursive`: passed, 0.39 s.
- `terraform -chdir=terraform/aws-foundation validate -no-color`:
  passed, 16.08 s.
- `terraform -chdir=terraform/aws-foundation test -no-color`:
  passed, 3/3, 14.09 s.
- `terraform -chdir=terraform/bootstrap validate -no-color`:
  passed, 15.91 s.
- `terraform -chdir=terraform/bootstrap test -no-color`:
  passed, 9/9, 14.49 s, including policy quota and scope checks.
- `git diff --check`: passed, 0.18 s. Changed files are English-only and all
  lines are at most 100 characters.
- `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`:
  passed, 40.09 s.
- GitHub CI, Bootstrap policy Plan/Apply, and EKS add-on Plan/Apply: pending.
- SpotBugs, JaCoCo report, and coverage verification are not applicable to
  this Terraform-only phase.

## Runtime state

EKS 1.37 and the `c7i-flex.large` node are active and Ready. The node type is
eligible under the account's AWS Free Plan but is billed at the published
regional on-demand rate before credits. No Argo CD Applications or database
PVCs have been installed by this phase.
