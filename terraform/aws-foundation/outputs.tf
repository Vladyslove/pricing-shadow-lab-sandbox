output "ecr_repository_url" {
  description = "Immutable application image repository."
  value       = aws_ecr_repository.application.repository_url
}

output "github_actions_role_arn" {
  description = "Main-branch-only ECR push role; null unless explicitly enabled."
  value       = try(aws_iam_role.github_actions[0].arn, null)
}

output "eks_cluster_arn" {
  description = "Short-lived EKS cluster ARN; null unless explicitly enabled."
  value       = try(aws_eks_cluster.platform[0].arn, null)
}

output "eks_cluster_name" {
  description = "EKS cluster name; null unless explicitly enabled."
  value       = try(aws_eks_cluster.platform[0].name, null)
}

output "eks_cluster_endpoint" {
  description = "IP-allowlisted EKS API endpoint; null unless explicitly enabled."
  value       = try(aws_eks_cluster.platform[0].endpoint, null)
}

output "eks_vpc_id" {
  description = "Short-lived EKS demo VPC ID; null unless explicitly enabled."
  value       = try(aws_vpc.eks[0].id, null)
}

output "eks_node_group_arn" {
  description = "Single-node managed node group ARN; null unless explicitly enabled."
  value       = try(aws_eks_node_group.platform[0].arn, null)
}

output "workflow_sqs_queue_urls" {
  description = "Workflow source queue URLs by environment; empty unless enabled."
  value = {
    for environment, queue in aws_sqs_queue.workflow : environment => queue.url
  }
}

output "workflow_sqs_dead_letter_queue_urls" {
  description = "Workflow DLQ URLs by environment; empty unless enabled."
  value = {
    for environment, queue in aws_sqs_queue.workflow_dead_letter :
    environment => queue.url
  }
}

output "workflow_sqs_role_arns" {
  description = "Pre-provisioned EKS Pod Identity role ARNs by environment."
  value = {
    for environment, role_arn in local.workflow_sqs_role_arns :
    environment => role_arn
  }
}

output "workflow_sqs_managed_policy_arns" {
  description = "Pre-provisioned workflow SQS policy ARNs by environment."
  value       = local.workflow_sqs_policy_arns
}
