# ADR 0020: Review Terraform Plans and Gate GitHub Actions Applies

- Status: Accepted for the AWS foundation workflow

## Context

The ECR foundation was first created from a local Terraform state. Repeating
plans and applies from different workstations or CI runners without shared
state can cause drift, duplicate-resource errors, or unsafe deletions.
Long-lived AWS keys in GitHub Actions are not an acceptable authentication
mechanism.

## Decision

Use an encrypted, versioned S3 backend with native state locking for the
foundation. Bootstrap the backend and GitHub OIDC provider once with a reviewed
operator plan and apply. Keep the one-time bootstrap state local and ignored;
migrate the existing foundation state into the S3 backend. Require the operator
to provide the expected AWS account ID from project settings and fail the
bootstrap plan if the active credentials point at another account. Match
GitHub's immutable OIDC subject format using the owner and repository IDs, not
only the mutable owner/repository names.

Run formatting, validation, and mocked Terraform tests on pull requests without
AWS credentials. A manual workflow dispatch from `main` creates and displays a
saved plan using a read-only OIDC role. The apply job waits for approval through
the `aws-terraform-apply` GitHub Environment and applies the exact saved plan
using a separate, narrowly scoped role.

## Consequences

- Resource additions, updates, deletions, and replacements are visible in the
  workflow summary and full plan before approval.
- The initial bootstrap remains an explicit one-time local operation because
  GitHub OIDC cannot be used until its provider and roles exist.
- The foundation workflow is initially scoped to ECR and its image-publishing
  role. EKS, Aurora, and networking require separately reviewed permissions
  and cost controls before being added.
- GitHub Environments, allowed branches, repository variables, and the apply
  reviewer require one-time repository configuration outside the YAML files.
