# ADR 0017: Keep the AWS Foundation Private and Opt-In

- Status: Proposed — Terraform guardrails define the foundation

## Context

The learning plan calls for ECR, EKS, existing private networking, and short
lived GitHub Actions credentials. Creating cloud resources automatically would
incur cost and require account-specific network and identity configuration.

## Decision

Add a Terraform foundation that assumes an existing VPC and private subnets,
creates an encrypted immutable ECR repository, and optionally creates a
private-only EKS control plane. Default `enable_eks` to false. Scope the
optional GitHub OIDC role to this repository's `main` branch and only the
permissions required to push its image. Keep the existing cost-bounded Aurora
module separate. CI may validate and test these plans, but must never apply
them.

## Consequences

- Terraform tests use a mocked AWS provider and do not need account
  credentials.
- Enabling EKS still incurs control-plane cost; a budget and teardown review
  remain mandatory before any apply.
- ECR image storage and retained artifacts can incur charges, so lifecycle
  retention remains bounded.
- Real environment promotion and EKS access policies require an explicit
  account-level review.
