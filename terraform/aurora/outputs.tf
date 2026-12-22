output "cluster_endpoint" {
  description = "Private writer endpoint for the Aurora PostgreSQL cluster."
  value       = aws_rds_cluster.pricing.endpoint
}

output "master_user_secret_arn" {
  description = "ARN for the AWS-managed master password secret."
  value       = aws_rds_cluster.pricing.master_user_secret[0].secret_arn
  sensitive   = true
}
