# ADR 0025: Keep Kubernetes PostgreSQL for the Current Lab

- Status: Proposed; awaiting user confirmation
- Date: 2026-12-26

## Context

The dev and stage API Applications currently use one PostgreSQL 16 pod and one
5 GiB gp3 PersistentVolumeClaim per environment. This is useful for the current
non-production lab but is not a highly available or managed-backup database.

`terraform/aurora` describes Aurora PostgreSQL Serverless v2. It has no local
state and has not been applied. It expects an existing VPC and at least two
private subnets. The current EKS foundation creates public subnets only; its
region is `eu-north-1`, while the Aurora module defaults to `eu-central-1`.
The current External Secrets configuration reads app credentials from
environment-specific secret paths; the Aurora module only outputs the
AWS-managed master-user secret ARN.

## Decision Proposal

- Keep the current Kubernetes PostgreSQL deployment for dev and stage.
- Do not apply Aurora as part of this phase.
- Revisit Aurora only if measured durability, recovery, or operations needs
  justify the additional monthly cost and the networking/credential work.

## Cost Snapshot

The AWS Price List API for `eu-north-1` on 2026-12-26 reported Aurora
Serverless v2 Standard compute at $0.14 per ACU-hour, storage at $0.11 per
GB-month, and Standard I/O at $0.00000021 per I/O.

The current module requests 0.5–1 ACU. At a continuous 730 hours/month, that
is approximately $51.10–$102.20/month ($1.68–$3.36/day) for compute alone.
Storage, I/O, backups above included allowances, and data transfer are
additional. The current 0.5 ACU minimum does not auto-pause; AWS requires a
zero minimum, which would introduce database resume latency.

ADR 0023 estimated the existing EKS environment at about $4.79/day. That is
an estimate, not an invoice. Since the API and engine still require the EKS
control plane and fixed worker, moving PostgreSQL would not currently remove
those fixed costs. It could reduce node pressure, but actual pod utilization
and resulting capacity savings have not been measured.

## Security and Operational Gates

- The Aurora module defaults to one writer, one-day backup retention, disabled
  deletion protection, and no final snapshot. These are lab defaults, not
  sufficient data-protection settings for retained important data.
- Its default security-group ingress is empty. The app would need a narrowly
  scoped path from EKS; prefer an explicit workload/security-group boundary
  over a broad VPC CIDR.
- Add the required private subnets in the current region and verify routing
  before planning Aurora. The current module's default region must not be used
  implicitly.
- Create or identify a least-privileged application database user and wire its
  secret into External Secrets. Do not pass the Aurora master password to the
  application.
- Test backup restore, connection-pool behavior, failover/recovery time, and
  cold resume before considering a migration.
- No Aurora apply or Terraform plan was run for this review. Read-only RDS
  inventory found zero clusters/instances in `eu-north-1`; the module's
  default-region live inventory was not confirmed.

## References

- [Amazon Aurora pricing](https://aws.amazon.com/rds/aurora/pricing/)
- [Aurora Serverless v2 auto-pause](https://docs.aws.amazon.com/AmazonRDS/latest/AuroraUserGuide/aurora-serverless-v2-auto-pause.html)
- [ADR 0014: Cost-bounded cloud delivery](0014-cloud-delivery.md)
- [ADR 0023: Stateless pricing engine service](0023-pricing-engine-service.md)
