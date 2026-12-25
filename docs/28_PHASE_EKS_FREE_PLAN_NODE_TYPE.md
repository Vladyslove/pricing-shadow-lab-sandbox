# Phase 28 — EKS Free Plan Node Type

## Cause

The AWS Free Plan rejected `t3.medium` with
`InvalidParameterCombination: The specified instance type is not eligible for
Free Tier`. The node group entered `CREATING`, created an Auto Scaling group,
and repeatedly failed to launch an instance. No EC2 node was created. The
cluster, VPC, subnets, and node group are in AWS; Terraform's latest remote
state did not yet include the node group while its create operation was
running.

## Selection

The account's EC2 `describe-instance-types` query with
`free-tier-eligible=true` returned `c7i-flex.large` as an eligible x86_64 type.
It has 2 vCPUs and 4 GiB RAM, matching `t3.medium` resources so the EKS node
does not lose CPU or memory capacity. The current Stockholm on-demand price is
$0.09077/hour.

The one-week baseline becomes about $33.50: $16.80 EKS control plane, $15.25
node compute, $0.84 public IPv4, $0.38 root gp3 volume, and $0.23 KMS key. That
is about $4.79/day or $14.36 for 72 hours. AWS Free Plan eligibility is not a
zero-cost guarantee; actual credits and account terms apply. Traffic, logs,
and future database volumes are excluded.

## Tests-only commit

- Commit `a8a2a22980f0afcb29880b2319c24a9cdcc736ba`:
  `test: require Free Tier eligible EKS node type`.
- `terraform -chdir=terraform/aws-foundation test -no-color`:
  **expected red**, exit 1; 2 passed, 1 failed, 9.07 s. The node type assertion
  failed because Terraform still configured `t3.medium`.
- `terraform fmt -check -recursive`: passed, 0.37 s.
- Pre-commit Spotless/Checkstyle: passed, 38 s.

## Implementation commit

- Commit: pending; `fix: use Free Tier eligible EKS node type`.
- Changes the managed node group to `c7i-flex.large` and updates the cost log.
- `terraform fmt -check -recursive`: passed, 0.34 s.
- `terraform -chdir=terraform/aws-foundation validate -no-color`:
  passed, 10.75 s.
- `terraform -chdir=terraform/aws-foundation test -no-color`:
  passed, 3/3, 7.78 s.
- `git diff --check`: passed; all added lines are at most 100 characters.
- Pre-commit Spotless/Checkstyle: passed, 30.65 s.
- SpotBugs, JaCoCo report, and coverage verification were not run because
  changes are limited to Terraform and documentation.
- GitHub CI and nodegroup retry: pending.
- Run `51821169313` was cancelled after repeated Free Tier rejection. Its
  orphaned, empty node group is being deleted. Do not retry Apply until EKS
  reports the node group and its Auto Scaling group are gone.

## Pricing sources

- [Amazon EC2 On-Demand pricing](https://aws.amazon.com/ec2/pricing/on-demand/)
- [Amazon EKS pricing](https://aws.amazon.com/eks/pricing/)
- [Amazon VPC pricing](https://aws.amazon.com/vpc/pricing/)
- [AWS KMS pricing](https://aws.amazon.com/kms/pricing/)
