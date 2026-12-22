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
