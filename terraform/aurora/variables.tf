variable "aws_region" {
  description = "AWS region for the optional Aurora lab."
  type        = string
  default     = "eu-central-1"
}

variable "name_prefix" {
  description = "Prefix used for Aurora resource identifiers."
  type        = string
  default     = "pricing-lab"

  validation {
    condition     = can(regex("^[a-z][a-z0-9-]*$", var.name_prefix))
    error_message = "name_prefix must start with a lowercase letter and use only lowercase letters, digits, or hyphens."
  }
}

variable "vpc_id" {
  description = "Existing VPC ID; this module does not create networking."
  type        = string
}

variable "private_subnet_ids" {
  description = "At least two private subnet IDs in different availability zones."
  type        = set(string)

  validation {
    condition     = length(var.private_subnet_ids) >= 2
    error_message = "Aurora requires at least two private subnets."
  }
}

variable "allowed_cidr_blocks" {
  description = "Optional client CIDRs for PostgreSQL; empty means no inbound rule."
  type        = set(string)
  default     = []

  validation {
    condition = alltrue([
      for cidr in var.allowed_cidr_blocks :
      cidr != "0.0.0.0/0" && cidr != "::/0"
    ])
    error_message = "Open access from all IPv4 or IPv6 addresses is not allowed."
  }
}

variable "database_name" {
  description = "Initial database name."
  type        = string
  default     = "pricing"
}

variable "master_username" {
  description = "Aurora master username; AWS manages the corresponding password."
  type        = string
  default     = "pricing_lab"
}

variable "engine_version" {
  description = "Aurora PostgreSQL engine version available in the selected region."
  type        = string
  default     = "16.6"
}
