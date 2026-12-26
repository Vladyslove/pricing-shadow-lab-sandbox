# Phase 42 — ECR Image Retention

## Policy

The foundation ECR lifecycle policy retains the ten newest tagged images and
three newest untagged images using separate rules. The tagged rule matches any
tag with `tagPatternList = ["*"]`; both rules count images with
`imageCountMoreThan` and expire older matches. ECR processes image expiration
asynchronously, so the policy update does not immediately remove images.

## Verification

### Tests-only commit

Commit `7d1e8186086ce7e98a8294117ff8a9537c54ffb8`
(`test: constrain ECR lifecycle retention`):

- `terraform -chdir=terraform/aws-foundation test -no-color` — expected red:
  2 runs passed, 1 failed with 3 retention assertions; 15.08 seconds.
- `terraform fmt -check -recursive terraform/aws-foundation` — passed;
  0.69 seconds.
- `terraform -chdir=terraform/aws-foundation validate -no-color` — passed;
  11.44 seconds.

### Implementation commit

Implementation commit (this commit):
`feat: reduce ECR image retention limits`.

- `terraform fmt terraform/aws-foundation/main.tf` — passed; 0.17 seconds.
- `terraform -chdir=terraform/aws-foundation test -no-color` — passed,
  3 runs; 8.69 seconds.
- `terraform fmt -check -recursive terraform/aws-foundation` — passed;
  0.24 seconds.
- `terraform -chdir=terraform/aws-foundation validate -no-color` — passed;
  9.79 seconds.
- Pull request CI and the reviewed Terraform plan/apply are pending.
