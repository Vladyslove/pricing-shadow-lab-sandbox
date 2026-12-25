locals {
  repository_name         = "${var.name_prefix}/pricing-shadow-lab"
  github_repository_parts = split("/", var.github_repository)
  github_subject = format(
    "repo:%s@%s/%s@%s:ref:refs/heads/main",
    local.github_repository_parts[0],
    var.github_repository_owner_id,
    local.github_repository_parts[1],
    var.github_repository_id
  )

  github_assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = "sts:AssumeRoleWithWebIdentity"
      Principal = {
        Federated = var.github_oidc_provider_arn
      }
      Condition = {
        StringEquals = {
          "token.actions.githubusercontent.com:aud" = "sts.amazonaws.com"
        }
        StringLike = {
          "token.actions.githubusercontent.com:sub" = local.github_subject
        }
      }
    }]
  })

  ecr_push_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect   = "Allow"
        Action   = ["ecr:GetAuthorizationToken"]
        Resource = "*"
      },
      {
        Effect = "Allow"
        Action = [
          "ecr:BatchGetImage",
          "ecr:BatchCheckLayerAvailability",
          "ecr:CompleteLayerUpload",
          "ecr:InitiateLayerUpload",
          "ecr:PutImage",
          "ecr:UploadLayerPart"
        ]
        Resource = aws_ecr_repository.application.arn
      }
    ]
  })

  eks_assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = "sts:AssumeRole"
      Principal = {
        Service = "eks.amazonaws.com"
      }
    }]
  })
}

provider "aws" {
  region = var.aws_region
}

resource "aws_ecr_repository" "application" {
  name                 = local.repository_name
  image_tag_mutability = "IMMUTABLE"
  force_delete         = false

  image_scanning_configuration {
    scan_on_push = true
  }

  encryption_configuration {
    encryption_type = "AES256"
  }

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Personal learning environment"
  }
}

resource "aws_ecr_lifecycle_policy" "application" {
  repository = aws_ecr_repository.application.name
  policy = jsonencode({
    rules = [
      {
        rulePriority = 1
        description  = "Expire untagged images after five images."
        selection = {
          tagStatus   = "untagged"
          countType   = "imageCountMoreThan"
          countNumber = 5
        }
        action = {
          type = "expire"
        }
      },
      {
        rulePriority = 2
        description  = "Keep the most recent twenty tagged images."
        selection = {
          tagStatus   = "any"
          countType   = "imageCountMoreThan"
          countNumber = 20
        }
        action = {
          type = "expire"
        }
      }
    ]
  })
}

resource "aws_iam_role" "github_actions" {
  count              = var.enable_github_actions_role ? 1 : 0
  name               = "${var.name_prefix}-github-ecr-push"
  assume_role_policy = local.github_assume_role_policy

  lifecycle {
    precondition {
      condition     = var.github_oidc_provider_arn != ""
      error_message = "Set the existing GitHub OIDC provider ARN before enabling this role."
    }
  }
}

resource "aws_iam_policy" "github_ecr_push" {
  count  = var.enable_github_actions_role ? 1 : 0
  name   = "${var.name_prefix}-github-ecr-push"
  policy = local.ecr_push_policy
}

resource "aws_iam_role_policy_attachment" "github_ecr_push" {
  count      = var.enable_github_actions_role ? 1 : 0
  role       = aws_iam_role.github_actions[0].name
  policy_arn = aws_iam_policy.github_ecr_push[0].arn
}

resource "aws_iam_role" "eks_cluster" {
  count              = var.enable_eks ? 1 : 0
  name               = "${var.name_prefix}-eks-cluster"
  assume_role_policy = local.eks_assume_role_policy
}

resource "aws_iam_role_policy_attachment" "eks_cluster" {
  count      = var.enable_eks ? 1 : 0
  role       = aws_iam_role.eks_cluster[0].name
  policy_arn = "arn:aws:iam::aws:policy/AmazonEKSClusterPolicy"
}

resource "aws_kms_key" "eks_secrets" {
  count                   = var.enable_eks ? 1 : 0
  description             = "Envelope encryption for EKS Kubernetes secrets."
  deletion_window_in_days = 7
  enable_key_rotation     = true

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "EKS secret encryption"
  }
}

resource "aws_eks_cluster" "platform" {
  count    = var.enable_eks ? 1 : 0
  name     = "${var.name_prefix}-platform"
  role_arn = aws_iam_role.eks_cluster[0].arn
  version  = var.eks_version

  vpc_config {
    subnet_ids              = sort(tolist(var.private_subnet_ids))
    endpoint_private_access = true
    endpoint_public_access  = false
  }

  encryption_config {
    resources = ["secrets"]

    provider {
      key_arn = aws_kms_key.eks_secrets[0].arn
    }
  }

  depends_on = [aws_iam_role_policy_attachment.eks_cluster]

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Personal learning environment"
  }
}
