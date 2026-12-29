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
  description = "Create the short-lived EKS demo VPC, control plane, and one node."
  type        = bool
  default     = false
}

variable "enable_workflow_sqs" {
  description = "Create the opt-in workflow SQS queues and EKS Pod Identity access."
  type        = bool
  default     = false

  validation {
    condition     = !var.enable_workflow_sqs || var.enable_eks
    error_message = "enable_workflow_sqs requires enable_eks."
  }
}

variable "eks_vpc_cidr" {
  description = "CIDR block for the short-lived public-subnet EKS demo VPC."
  type        = string
  default     = "10.40.0.0/16"

  validation {
    condition     = can(cidrhost(var.eks_vpc_cidr, 0))
    error_message = "eks_vpc_cidr must be a valid IPv4 CIDR block."
  }
}

variable "eks_admin_cidr" {
  description = "The operator's single public IPv4 address allowed to reach EKS."
  type        = string
  default     = ""

  validation {
    condition = !var.enable_eks || (
      can(cidrhost(var.eks_admin_cidr, 0)) &&
      can(regex("/32$", var.eks_admin_cidr))
    )
    error_message = "Set eks_admin_cidr to the operator's public IPv4 /32."
  }
}

variable "eks_admin_role_arn" {
  description = "Existing IAM role granted Kubernetes cluster-admin access."
  type        = string
  default     = ""

  validation {
    condition = !var.enable_eks || can(regex(
      "^arn:aws:iam::[0-9]{12}:role/.+$",
      var.eks_admin_role_arn
    ))
    error_message = "Set eks_admin_role_arn to an existing IAM role ARN."
  }
}

variable "eks_version" {
  description = "Standard-support Kubernetes version for the optional EKS control plane."
  type        = string
  default     = "1.37"
}
