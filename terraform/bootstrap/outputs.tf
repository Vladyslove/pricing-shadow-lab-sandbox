output "terraform_state_bucket_name" {
  description = "Private, versioned S3 bucket used by the foundation state backend."
  value       = aws_s3_bucket.terraform_state.bucket
}

output "github_oidc_provider_arn" {
  description = "Account-level GitHub Actions OIDC provider ARN."
  value       = aws_iam_openid_connect_provider.github_actions.arn
}

output "terraform_plan_role_arn" {
  description = "OIDC role for read-only Terraform plans."
  value       = aws_iam_role.terraform_plan.arn
}

output "terraform_apply_role_arn" {
  description = "OIDC role for environment-approved Terraform applies."
  value       = aws_iam_role.terraform_apply.arn
}

output "workflow_sqs_role_arns" {
  description = "Bootstrap-managed environment-scoped EKS Pod Identity role ARNs."
  value = {
    for environment, role in aws_iam_role.workflow_sqs :
    environment => role.arn
  }
}

output "workflow_sqs_managed_policy_arns" {
  description = "Bootstrap-managed fixed SQS permission policy ARNs."
  value = {
    for environment, policy in aws_iam_policy.workflow_sqs :
    environment => policy.arn
  }
}
