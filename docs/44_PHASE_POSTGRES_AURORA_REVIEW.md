# Phase 44 — PostgreSQL and Aurora Review

## Scope

Read-only comparison of the current PostgreSQL runtime with the optional
Aurora PostgreSQL Serverless v2 Terraform module. No Terraform plan/apply or
AWS resource changes were made.

## Findings

- Dev and stage each have one PostgreSQL 16 pod with a bound 5 GiB gp3 volume.
  The StorageClass uses `reclaimPolicy: Delete`; this is not a managed backup
  or high-availability design.
- The Aurora module has no local state and is not applied. It requires an
  existing VPC plus two private subnets; the current EKS foundation defines
  public subnets only. The module defaults to `eu-central-1`, while current
  EKS is in `eu-north-1`.
- Current app credentials are sourced from environment-specific Secrets
  Manager paths. The Aurora module outputs a separate AWS-managed master-user
  secret and does not wire a least-privileged app credential into External
  Secrets.
- Read-only RDS inventory in `eu-north-1` returned zero DB clusters and
  instances. Inventory in the module's default region was not confirmed.
- The Aurora module's 0.5 ACU minimum prevents auto-pause. It configures only
  one writer, one-day backups, no deletion protection, and skips the final
  snapshot.

## Cost Estimate

The AWS Price List snapshot for `eu-north-1` on 2026-12-26 showed $0.14 per
Aurora Serverless v2 Standard ACU-hour, $0.11 per GB-month of Aurora Standard
storage, and $0.00000021 per Standard I/O.

At continuous capacity for a 730-hour month:

| Capacity | Compute only | Approximate daily compute |
| ---: | ---: | ---: |
| 0.5 ACU minimum | $51.10/month | $1.68/day |
| 1.0 ACU maximum | $102.20/month | $3.36/day |

Storage, I/O, backup overages, data transfer, and any networking changes are
additional. The existing EKS estimate in ADR 0023 is about $4.79/day, not an
invoice. Because the EKS node/control plane remain for the API and engine,
Aurora would be additive at current capacity rather than replacing those
fixed costs.

## Recommendation

Keep Kubernetes PostgreSQL for the current lab; leave Aurora as an optional
future exercise. Reconsider only if managed backups, recovery, or operational
requirements justify the added cost and the network/credential integration.
ADR 0025 records this as a proposed decision pending user confirmation.

## Verification

- `aws rds describe-db-clusters` and `describe-db-instances` in `eu-north-1`:
  read-only, both returned zero resources.
- `kubectl --context pricing-lab-eks` PVC inventory: dev and stage volumes
  both `Bound`, 5 GiB, `gp3`.
- AWS Pricing API: read-only query for `AmazonRDS` products in `eu-north-1`.
- Terraform plan/apply: not run.
