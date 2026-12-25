# Phase 27 — EKS: IAM and Cost Control

## One-week run estimate

Checked on 2026-12-25 for `eu-north-1`, 168 hours, one cluster, one
`c7i-flex.large`, 20 GiB gp3, one public IPv4 address, and one KMS key.

| Component | 168-hour calculation | Estimate |
| --- | --- | ---: |
| EKS 1.37, Standard Support | 168 × $0.10 | $16.80 |
| EC2 `c7i-flex.large` Linux | 168 × $0.09077 | $15.25 |
| Node public IPv4 | 168 × $0.005 | $0.84 |
| gp3 root volume, 20 GiB | 20 × $0.0836 × 168/730 | $0.38 |
| Customer-managed KMS key | $1/month × 168/730 | $0.23 |
| **Baseline estimate** |  | **$33.50** |

That is about $4.79 per 24-hour day or $145.58 for 730 hours. The weekly
estimate assumes the cluster and node remain provisioned continuously.

This estimate covers fixed components; it is not a hard spending cap. It
excludes cross-AZ traffic, internet egress, future PostgreSQL PVCs, logs, and
taxes. The topology has no NAT Gateway, load balancer, or EKS Capabilities.
CloudWatch control-plane logs are disabled. AWS Budgets sends alerts but does
not automatically stop charges.

The previous Terraform default, `1.34`, entered Extended Support on
2026-12-02. At that version, the EKS control plane alone costs $0.60/hour, or
$100.80/week; the baseline with `c7i-flex.large` would be about $117.50. The
default is now `1.37`, which was in Standard Support through 2027-12-01 at the
time of this estimate.

AWS Free Plan rejected the original `t3.medium` because it is not Free Tier
eligible. The node type is now `c7i-flex.large`, which the account's
`free-tier-eligible=true` instance-type query lists as eligible. It has the
same 2 vCPUs and 4 GiB memory, but costs $0.09077/hour in Stockholm. Eligibility
does not mean zero cost; credits and account-plan terms still apply.

## Incident and fix

Apply run `51786344742` created the VPC, Internet Gateway, EKS IAM roles, and
KMS key, then stopped at `ec2:CreateSubnet` and `ec2:CreateRouteTable`. No
subnets, cluster, or node group were created. The request-tag condition was
being evaluated against the existing VPC ARN, where authorization must check
the VPC's resource tags.

The policy separates the permissions: subnet and route-table creation is
allowed only in `pricing-lab-platform-vpc` with `ManagedBy` and `Purpose` tags.
New child resources are further restricted by region, request tags, and a Name
pattern. `CreateTags` requires both ownership tags and retains the tag-key
allowlist.

## Tests-only commit

- Commit `90165dd071cedf398e052ea164a27ea455c61bbd`:
  `test: scope EKS child network creation to tagged VPC`.
- `terraform -chdir=terraform/bootstrap test -no-color`:
  **expected red**, exit 1; 6 passed, 1 failed, 8.05 s. The new assertions
  failed because the separate parent-VPC and tagged-child permissions were
  missing.
- `terraform fmt -check -recursive`: passed, 0.41 s.
- Pre-commit:
  `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`:
  passed, 42 s.

## Implementation commit

- Commit `eebf7f9ae6f5e97e34731486700127143e6e3c96`:
  `fix: scope EKS network creation and select standard-support version`.
- Updates IAM conditions, the EKS default version, and cloud cost documentation.
- `terraform fmt -check -recursive`: passed, 0.32 s.
- `terraform -chdir=terraform/bootstrap validate -no-color`: passed, 9.85 s.
- `terraform -chdir=terraform/bootstrap test -no-color`:
  passed, 7/7, 11.10 s.
- `terraform -chdir=terraform/aws-foundation validate -no-color`:
  passed, 14.10 s.
- `terraform -chdir=terraform/aws-foundation test -no-color`:
  passed, 3/3, 8.79 s.
- `git diff --check`: passed, 0.33 s. All changed lines were at most 100
  characters.
- `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`:
  passed, 35.71 s.
- SpotBugs, JaCoCo report, and coverage verification were not run because
  changes were limited to Terraform and documentation.
- PR #21 CI passed: `validate`, 44 s; `submit-gradle`, 46 s. Plan and Apply
  were skipped for pull-request validation as designed.
## Post-merge AWS steps

- The local Bootstrap plan reported 0 adds, 1 change, and 0 destroys in
  16.15 s. It changed only `aws_iam_role_policy.terraform_apply`.
- `terraform -chdir=terraform/bootstrap apply -input=false
  .terraform/eks-iam-retry.tfplan`: passed, 0 added, 1 changed, 0 destroyed,
  10.15 s.
- Readback of the live Apply policy confirmed the parent-VPC resource-tag
  conditions and child-resource request-tag conditions.
- Terraform workflow run `51794603561`: validation and Plan passed. Apply is
  partially applied. The EKS 1.37 control plane and network are active, but
  `CreateNodegroup` failed because the Apply role could not call `iam:GetRole`
  for `AWSServiceRoleForAmazonEKSNodegroup`. No node group exists yet. The
  partial resources are present in remote Terraform state. Until the node
  group is created, the EKS control plane alone costs $0.10/hour.
- Run `51820278560` approved the node-group-only plan, but the `t3.medium`
  launch was rejected because it is not Free Tier eligible.
- Run `51821169313` is retrying the failed node group; its Auto Scaling group
  exists but has no instances. The replacement node type is addressed in
  Phase 28.

## Nodegroup service-linked-role permission fix

The Apply role already has `iam:CreateServiceLinkedRole` restricted to the EKS
cluster and node-group service names. The retry adds `iam:GetRole` only for the
exact `AWSServiceRoleForAmazonEKSNodegroup` role ARN; it does not grant general
role inspection or role creation permissions.

### Tests-only commit

- Commit `d9fad12bf46e030d23ad7b7418fd6e866377e9f9`:
  `test: require scoped GetRole for EKS nodegroup SLR`.
- `terraform -chdir=terraform/bootstrap test -no-color`:
  **expected red**, exit 1; 7 passed, 1 failed, 9.71 s. The regression test
  failed because the Apply policy had no exact-resource `iam:GetRole` statement.
- `terraform fmt -check -recursive`: passed, 0.33 s.
- Pre-commit `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`:
  passed, 29 s.

### Implementation commit

- Commit: this implementation commit;
  `fix: allow GetRole on the EKS nodegroup service-linked role`.
- Adds a single-resource `iam:GetRole` permission to the Bootstrap Apply policy.
- `terraform fmt -check -recursive`: passed, 0.29 s.
- `terraform -chdir=terraform/bootstrap validate -no-color`: passed, 9.95 s.
- `terraform -chdir=terraform/bootstrap test -no-color`: passed, 8/8, 10.28 s.
- `terraform -chdir=terraform/aws-foundation validate -no-color`:
  passed, 11.32 s.
- `terraform -chdir=terraform/aws-foundation test -no-color`:
  passed, 3/3, 9.66 s.
- `git diff --check`: passed, 0.35 s; all added lines were at most 100
  characters.
- `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`:
  passed, 30.60 s.
- Bootstrap plan/apply and GitHub CI: pending.
- SpotBugs, JaCoCo report, and coverage verification were not run because
  this change only modifies Terraform and documentation.

## Pricing sources

- [Amazon EKS pricing](https://aws.amazon.com/eks/pricing/)
- [EKS Kubernetes version lifecycle][eks-lifecycle]
- [Amazon VPC public IPv4 pricing](https://aws.amazon.com/vpc/pricing/)
- [Amazon EC2 pricing](https://aws.amazon.com/ec2/pricing/on-demand/)
- [AWS KMS pricing](https://aws.amazon.com/kms/pricing/)

[eks-lifecycle]: https://docs.aws.amazon.com/eks/latest/userguide/kubernetes-versions.html
