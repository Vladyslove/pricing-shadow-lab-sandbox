# Phase 26 - EKS Network Tag Authorization

## Tests-only commit

- Commit: `a80e06e test: require allowed EKS network tag keys`.
- Command: `terraform -chdir=terraform/bootstrap test -no-color`.
- Expected red: **FAILED**, 5 passed and 1 failed. The Copilot change allowed
  only `ManagedBy` and `Purpose`, omitting `Name` and the Kubernetes subnet tags.
- Measured duration: **9.4 s**.
- Pre-commit hook:
  `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest` -
  **BUILD SUCCESSFUL, 29 s**.

## Implementation commit

- Commit: this commit, `fix: allow required tags for EKS network resources`.
- Kept `ec2:CreateAction` on the `ec2:CreateTags` permission, where AWS provides
  that condition key. Expanded the constrained tag-key allowlist to the exact
  `Name`, `ManagedBy`, `Purpose`, cluster, and ELB-role tags used by Terraform.
- `terraform -chdir=terraform/bootstrap fmt -check` -
  **passed, 0.2 s**.
- `terraform -chdir=terraform/bootstrap validate -no-color` -
  **passed, 9.0 s**.
- `terraform -chdir=terraform/bootstrap test -no-color` -
  **passed, 6/6 tests, 9.8 s**.
- No AWS policy Apply ran. The IAM change is code-only until the reviewed
  Bootstrap plan is manually applied.
- GitHub PR validation is pending.
