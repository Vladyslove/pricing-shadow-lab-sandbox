data "aws_caller_identity" "current" {
  lifecycle {
    postcondition {
      condition     = self.account_id == var.expected_account_id
      error_message = "The active AWS account does not match expected_account_id."
    }
  }
}

provider "aws" {
  region = var.aws_region
}

locals {
  account_id = data.aws_caller_identity.current.account_id
  bucket_name = format(
    "%s-tfstate-%s",
    var.name_prefix,
    local.account_id
  )
  state_bucket_arn = aws_s3_bucket.terraform_state.arn
  state_file_arn   = "${local.state_bucket_arn}/foundation/terraform.tfstate"
  state_lock_arn   = "${local.state_bucket_arn}/foundation/terraform.tfstate.tflock"
  ecr_repository_arn = format(
    "arn:aws:ecr:%s:%s:repository/%s/pricing-shadow-lab",
    var.aws_region,
    local.account_id,
    var.name_prefix
  )
  github_oidc_issuer      = "https://token.actions.githubusercontent.com"
  github_repository_parts = split("/", var.github_repository)
  plan_subject = format(
    "repo:%s@%s/%s@%s:environment:aws-terraform-plan",
    local.github_repository_parts[0],
    var.github_repository_owner_id,
    local.github_repository_parts[1],
    var.github_repository_id
  )
  apply_subject = format(
    "repo:%s@%s/%s@%s:environment:aws-terraform-apply",
    local.github_repository_parts[0],
    var.github_repository_owner_id,
    local.github_repository_parts[1],
    var.github_repository_id
  )

  terraform_plan_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "ReadTerraformStateBucket"
        Effect   = "Allow"
        Action   = ["s3:GetBucketLocation", "s3:ListBucket"]
        Resource = local.state_bucket_arn
      },
      {
        Sid      = "ReadFoundationState"
        Effect   = "Allow"
        Action   = ["s3:GetObject"]
        Resource = local.state_file_arn
      },
      {
        Sid      = "ManageStateLock"
        Effect   = "Allow"
        Action   = ["s3:GetObject", "s3:PutObject", "s3:DeleteObject"]
        Resource = local.state_lock_arn
      },
      {
        Sid      = "ListEcrRepositories"
        Effect   = "Allow"
        Action   = ["ecr:DescribeRepositories"]
        Resource = "*"
      },
      {
        Sid      = "ReadEcrFoundation"
        Effect   = "Allow"
        Action   = ["ecr:GetLifecyclePolicy", "ecr:ListTagsForResource"]
        Resource = local.ecr_repository_arn
      },
      {
        Sid    = "ReadPublisherRole"
        Effect = "Allow"
        Action = [
          "iam:GetRole",
          "iam:GetPolicy",
          "iam:GetPolicyVersion",
          "iam:ListAttachedRolePolicies",
          "iam:ListRolePolicies",
          "iam:ListPolicyVersions"
        ]
        Resource = [
          "arn:aws:iam::${local.account_id}:role/${var.name_prefix}-github-ecr-push",
          "arn:aws:iam::${local.account_id}:policy/${var.name_prefix}-github-ecr-push"
        ]
      },
      {
        Sid      = "ReadCallerIdentity"
        Effect   = "Allow"
        Action   = ["sts:GetCallerIdentity"]
        Resource = "*"
      }
    ]
  })

  terraform_apply_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "ReadTerraformStateBucket"
        Effect   = "Allow"
        Action   = ["s3:GetBucketLocation", "s3:ListBucket"]
        Resource = local.state_bucket_arn
      },
      {
        Sid      = "UpdateFoundationState"
        Effect   = "Allow"
        Action   = ["s3:GetObject", "s3:PutObject"]
        Resource = local.state_file_arn
      },
      {
        Sid      = "ManageStateLock"
        Effect   = "Allow"
        Action   = ["s3:GetObject", "s3:PutObject", "s3:DeleteObject"]
        Resource = local.state_lock_arn
      },
      {
        Sid      = "ListEcrRepositories"
        Effect   = "Allow"
        Action   = ["ecr:DescribeRepositories"]
        Resource = "*"
      },
      {
        Sid    = "ManageEcrFoundation"
        Effect = "Allow"
        Action = [
          "ecr:CreateRepository",
          "ecr:DeleteRepository",
          "ecr:ListTagsForResource",
          "ecr:GetLifecyclePolicy",
          "ecr:PutLifecyclePolicy",
          "ecr:DeleteLifecyclePolicy",
          "ecr:PutImageScanningConfiguration",
          "ecr:PutImageTagMutability",
          "ecr:TagResource",
          "ecr:UntagResource"
        ]
        Resource = local.ecr_repository_arn
      },
      {
        Sid    = "ManagePublisherRole"
        Effect = "Allow"
        Action = [
          "iam:CreateRole",
          "iam:DeleteRole",
          "iam:GetRole",
          "iam:UpdateAssumeRolePolicy",
          "iam:TagRole",
          "iam:UntagRole",
          "iam:AttachRolePolicy",
          "iam:DetachRolePolicy",
          "iam:ListAttachedRolePolicies",
          "iam:ListRolePolicies"
        ]
        Resource = "arn:aws:iam::${local.account_id}:role/${var.name_prefix}-github-ecr-push"
      },
      {
        Sid    = "ManagePublisherPolicy"
        Effect = "Allow"
        Action = [
          "iam:CreatePolicy",
          "iam:CreatePolicyVersion",
          "iam:DeletePolicy",
          "iam:DeletePolicyVersion",
          "iam:GetPolicy",
          "iam:GetPolicyVersion",
          "iam:ListPolicyVersions",
          "iam:SetDefaultPolicyVersion",
          "iam:TagPolicy",
          "iam:UntagPolicy"
        ]
        Resource = "arn:aws:iam::${local.account_id}:policy/${var.name_prefix}-github-ecr-push"
      },
      {
        Sid      = "ReadCallerIdentity"
        Effect   = "Allow"
        Action   = ["sts:GetCallerIdentity"]
        Resource = "*"
      }
    ]
  })
}

resource "aws_s3_bucket" "terraform_state" {
  bucket        = local.bucket_name
  force_destroy = false

  lifecycle {
    prevent_destroy = true
  }

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Terraform state for the personal pricing lab"
  }
}

resource "aws_s3_bucket_public_access_block" "terraform_state" {
  bucket                  = aws_s3_bucket.terraform_state.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_versioning" "terraform_state" {
  bucket = aws_s3_bucket.terraform_state.id

  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "terraform_state" {
  bucket = aws_s3_bucket.terraform_state.id

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_iam_openid_connect_provider" "github_actions" {
  url            = local.github_oidc_issuer
  client_id_list = ["sts.amazonaws.com"]
  depends_on     = [data.aws_caller_identity.current]

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "GitHub Actions workload identity"
  }
}

resource "aws_iam_role" "terraform_plan" {
  name = "${var.name_prefix}-github-terraform-plan"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = "sts:AssumeRoleWithWebIdentity"
      Principal = {
        Federated = aws_iam_openid_connect_provider.github_actions.arn
      }
      Condition = {
        StringEquals = {
          "token.actions.githubusercontent.com:aud" = "sts.amazonaws.com"
          "token.actions.githubusercontent.com:sub" = local.plan_subject
        }
      }
    }]
  })
  max_session_duration = 3600

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Read-only Terraform plan for GitHub Actions"
  }
}

resource "aws_iam_role_policy" "terraform_plan" {
  name   = "${var.name_prefix}-github-terraform-plan"
  role   = aws_iam_role.terraform_plan.id
  policy = local.terraform_plan_policy
}

resource "aws_iam_role" "terraform_apply" {
  name = "${var.name_prefix}-github-terraform-apply"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = "sts:AssumeRoleWithWebIdentity"
      Principal = {
        Federated = aws_iam_openid_connect_provider.github_actions.arn
      }
      Condition = {
        StringEquals = {
          "token.actions.githubusercontent.com:aud" = "sts.amazonaws.com"
          "token.actions.githubusercontent.com:sub" = local.apply_subject
        }
      }
    }]
  })
  max_session_duration = 3600

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Approved Terraform apply for GitHub Actions"
  }
}

resource "aws_iam_role_policy" "terraform_apply" {
  name   = "${var.name_prefix}-github-terraform-apply"
  role   = aws_iam_role.terraform_apply.id
  policy = local.terraform_apply_policy
}
