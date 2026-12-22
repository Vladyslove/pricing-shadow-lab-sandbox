variable "aws_region" {
  description = "AWS region for the optional platform foundation."
  type        = string
  default     = "eu-central-1"
}

variable "name_prefix" {
  description = "Prefix used for ECR, IAM, KMS, and EKS names."
  type        = string
  default     = "pricing-lab"

  validation {
    condition     = can(regex("^[a-z][a-z0-9-]*$", var.name_prefix))
    error_message = "Use lowercase letters, digits, and hyphens in name_prefix."
  }
}

variable "github_repository" {
  description = "GitHub owner/repository allowed to push images from its main branch."
  type        = string
  default     = "Vladyslove/pricing-shadow-lab-sandbox"

  validation {
    condition     = can(regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$", var.github_repository))
    error_message = "github_repository must be in owner/repository format."
  }
}

variable "github_repository_owner_id" {
  description = "Immutable GitHub owner ID used in the publisher role's OIDC subject."
  type        = string
  default     = ""

  validation {
    condition = !var.enable_github_actions_role || can(regex(
      "^[0-9]+$",
      var.github_repository_owner_id
    ))
    error_message = "Set the numeric GitHub owner ID when enabling the publisher role."
  }
}

variable "github_repository_id" {
  description = "Immutable GitHub repository ID used in the publisher role's OIDC subject."
  type        = string
  default     = ""

  validation {
    condition = !var.enable_github_actions_role || can(regex(
      "^[0-9]+$",
      var.github_repository_id
    ))
    error_message = "Set the numeric GitHub repository ID when enabling the publisher role."
  }
}

variable "github_oidc_provider_arn" {
  description = "Existing account-level GitHub Actions OIDC provider ARN."
  type        = string
  default     = ""

  validation {
    condition = !var.enable_github_actions_role || can(regex(
      "^arn:aws:iam::[0-9]{12}:oidc-provider/token.actions.githubusercontent.com$",
      var.github_oidc_provider_arn
    ))
    error_message = "Set the GitHub Actions OIDC provider ARN when enabling its role."
  }
}

variable "enable_github_actions_role" {
  description = "Create a main-branch-scoped role for pushing images to ECR."
  type        = bool
  default     = false
}

variable "enable_eks" {
  description = "Create the private EKS control plane; incurs AWS charges when enabled."
  type        = bool
  default     = false
}

variable "private_subnet_ids" {
  description = "Existing private subnet IDs for the optional EKS control plane."
  type        = set(string)
  default     = []

  validation {
    condition     = !var.enable_eks || length(var.private_subnet_ids) >= 2
    error_message = "At least two private subnets are required when EKS is enabled."
  }
}

variable "eks_version" {
  description = "Kubernetes version for the optional EKS control plane."
  type        = string
  default     = "1.34"
}
