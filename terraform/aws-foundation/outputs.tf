output "ecr_repository_url" {
  description = "Immutable application image repository."
  value       = aws_ecr_repository.application.repository_url
}

output "github_actions_role_arn" {
  description = "Main-branch-only ECR push role; null unless explicitly enabled."
  value       = try(aws_iam_role.github_actions[0].arn, null)
}

output "eks_cluster_arn" {
  description = "Private EKS control-plane ARN; null unless explicitly enabled."
  value       = try(aws_eks_cluster.platform[0].arn, null)
}
