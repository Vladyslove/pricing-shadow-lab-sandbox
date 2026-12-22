variable "aws_region" {
  description = "AWS Region for the Terraform bootstrap resources."
  type        = string
  default     = "eu-north-1"
}

variable "expected_account_id" {
  description = "AWS account ID from project settings; prevents bootstrapping another account."
  type        = string

  validation {
    condition     = can(regex("^[0-9]{12}$", var.expected_account_id))
    error_message = "expected_account_id must be a 12-digit AWS account ID."
  }
}

variable "name_prefix" {
  description = "Prefix used for the state bucket and GitHub Actions roles."
  type        = string
  default     = "pricing-lab"

  validation {
    condition     = can(regex("^[a-z][a-z0-9-]*$", var.name_prefix))
    error_message = "Use lowercase letters, digits, and hyphens in name_prefix."
  }
}

variable "github_repository" {
  description = "GitHub owner/repository allowed to assume deployment roles."
  type        = string
  default     = "Vladyslove/pricing-shadow-lab-sandbox"

  validation {
    condition = can(regex(
      "^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$",
      var.github_repository
    ))
    error_message = "github_repository must be in owner/repository format."
  }
}


variable "github_repository_owner_id" {
  description = "Immutable GitHub owner ID used in OIDC subject claims."
  type        = string

  validation {
    condition     = can(regex("^[0-9]+$", var.github_repository_owner_id))
    error_message = "github_repository_owner_id must contain only digits."
  }
}

variable "github_repository_id" {
  description = "Immutable GitHub repository ID used in OIDC subject claims."
  type        = string

  validation {
    condition     = can(regex("^[0-9]+$", var.github_repository_id))
    error_message = "github_repository_id must contain only digits."
  }
}
