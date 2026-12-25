# Phase 24 - ECR Manifest Permission

## Tests-only commit

- Commit: `ad5fb0e test: require ECR manifest read permission`.
- Command: `terraform -chdir=terraform/aws-foundation test -no-color`.
- Expected red: **FAILED**, 2 passed and 1 failed because the policy lacked
  `ecr:BatchGetImage`.
- Measured duration: **10.8 s**.
- The test uses a mocked AWS provider and a plan-time ECR repository ARN override;
  it does not call AWS.
- Pre-commit hook:
  `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest` -
  **BUILD SUCCESSFUL, 41 s**. SpotBugs and JaCoCo do not apply to this Terraform
  tests-only commit.

## Implementation commit

- Commit: `debadba fix: allow ECR manifest checks during image push`.
- Added `ecr:BatchGetImage` to the IAM policy action list scoped to the ECR
  application repository.
- `terraform -chdir=terraform/aws-foundation fmt -check` -
  **passed, 0.2 s**.
- `terraform -chdir=terraform/aws-foundation validate -no-color` -
  **passed, 11.5 s**.
- `terraform -chdir=terraform/aws-foundation test -no-color` -
  **passed, 3/3 tests, 11.5 s**.
- `terraform -chdir=terraform/aws-foundation init -backend=false -input=false
  -lockfile=readonly` - **FAILED, 0.7 s**: local AWS credentials had an invalid
  session token during STS validation. No Apply ran and no AWS resources changed.
- PR #17 GitHub checks passed: Terraform `validate` run `51760664504`
  (**33 s**) and Automatic Dependency Submission run `51760617873` (**54 s**).
  Terraform `plan` and `apply` were skipped for the pull request.
- The image-publish retry authenticated, logged in to ECR, built the image and
  uploaded layer blobs, but ECR returned HTTP 403 for the manifest request.
- PR #17 is open. The IAM policy change is not active in AWS until the reviewed
  Terraform plan is manually approved and applied.
