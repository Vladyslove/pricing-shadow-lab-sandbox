locals {
  repository_name  = "${var.name_prefix}/pricing-shadow-lab"
  eks_cluster_name = "${var.name_prefix}-platform"
  workflow_namespace_by_environment = {
    dev   = "pricing-dev"
    stage = "pricing-stage"
  }
  github_repository_parts = split("/", var.github_repository)
  eks_availability_zones = var.enable_eks ? slice(
    sort(data.aws_availability_zones.eks[0].names),
    0,
    2
  ) : []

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

  eks_node_assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = "sts:AssumeRole"
      Principal = {
        Service = "ec2.amazonaws.com"
      }
    }]
  })
}

data "aws_availability_zones" "eks" {
  count = var.enable_eks ? 1 : 0
  state = "available"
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
        description  = "Keep the three newest untagged images."
        selection = {
          tagStatus   = "untagged"
          countType   = "imageCountMoreThan"
          countNumber = 3
        }
        action = {
          type = "expire"
        }
      },
      {
        rulePriority = 2
        description  = "Keep the ten newest tagged images."
        selection = {
          tagStatus      = "tagged"
          tagPatternList = ["*"]
          countType      = "imageCountMoreThan"
          countNumber    = 10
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

resource "aws_vpc" "eks" {
  count                = var.enable_eks ? 1 : 0
  cidr_block           = var.eks_vpc_cidr
  enable_dns_hostnames = true
  enable_dns_support   = true

  tags = {
    Name      = "${local.eks_cluster_name}-vpc"
    ManagedBy = "Terraform"
    Purpose   = "Short-lived EKS demo"
  }
}

resource "aws_internet_gateway" "eks" {
  count  = var.enable_eks ? 1 : 0
  vpc_id = aws_vpc.eks[0].id

  tags = {
    Name      = "${local.eks_cluster_name}-igw"
    ManagedBy = "Terraform"
    Purpose   = "Short-lived EKS demo"
  }
}

resource "aws_subnet" "eks_public" {
  count                   = var.enable_eks ? 2 : 0
  vpc_id                  = aws_vpc.eks[0].id
  cidr_block              = cidrsubnet(var.eks_vpc_cidr, 8, count.index)
  availability_zone       = local.eks_availability_zones[count.index]
  map_public_ip_on_launch = true

  tags = merge(
    {
      Name      = "${local.eks_cluster_name}-public-${count.index + 1}"
      ManagedBy = "Terraform"
      Purpose   = "Short-lived EKS demo"
    },
    {
      "kubernetes.io/cluster/${local.eks_cluster_name}" = "shared"
    },
    {
      "kubernetes.io/role/elb" = "1"
    }
  )
}

resource "aws_route_table" "eks_public" {
  count  = var.enable_eks ? 1 : 0
  vpc_id = aws_vpc.eks[0].id

  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.eks[0].id
  }

  tags = {
    Name      = "${local.eks_cluster_name}-public"
    ManagedBy = "Terraform"
    Purpose   = "Short-lived EKS demo"
  }
}

resource "aws_route_table_association" "eks_public" {
  count          = var.enable_eks ? 2 : 0
  subnet_id      = aws_subnet.eks_public[count.index].id
  route_table_id = aws_route_table.eks_public[0].id
}

resource "aws_iam_role" "eks_cluster" {
  count              = var.enable_eks ? 1 : 0
  name               = "${local.eks_cluster_name}-cluster"
  assume_role_policy = local.eks_assume_role_policy

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Short-lived EKS demo"
  }
}

resource "aws_iam_role_policy_attachment" "eks_cluster" {
  count      = var.enable_eks ? 1 : 0
  role       = aws_iam_role.eks_cluster[0].name
  policy_arn = "arn:aws:iam::aws:policy/AmazonEKSClusterPolicy"
}

resource "aws_iam_role" "eks_nodes" {
  count              = var.enable_eks ? 1 : 0
  name               = "${local.eks_cluster_name}-nodes"
  assume_role_policy = local.eks_node_assume_role_policy

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Short-lived EKS demo"
  }
}

resource "aws_iam_role_policy_attachment" "eks_nodes_worker" {
  count      = var.enable_eks ? 1 : 0
  role       = aws_iam_role.eks_nodes[0].name
  policy_arn = "arn:aws:iam::aws:policy/AmazonEKSWorkerNodePolicy"
}

resource "aws_iam_role_policy_attachment" "eks_nodes_cni" {
  count      = var.enable_eks ? 1 : 0
  role       = aws_iam_role.eks_nodes[0].name
  policy_arn = "arn:aws:iam::aws:policy/AmazonEKS_CNI_Policy"
}

resource "aws_iam_role_policy_attachment" "eks_nodes_ecr" {
  count      = var.enable_eks ? 1 : 0
  role       = aws_iam_role.eks_nodes[0].name
  policy_arn = "arn:aws:iam::aws:policy/AmazonEC2ContainerRegistryReadOnly"
}

resource "aws_iam_role" "eks_ebs_csi" {
  count = var.enable_eks ? 1 : 0
  name  = "${local.eks_cluster_name}-ebs-csi"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Principal = {
        Service = "pods.eks.amazonaws.com"
      }
      Action = [
        "sts:AssumeRole",
        "sts:TagSession"
      ]
    }]
  })

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "EBS CSI driver for the EKS demo"
  }
}

resource "aws_iam_role_policy_attachment" "eks_ebs_csi" {
  count      = var.enable_eks ? 1 : 0
  role       = aws_iam_role.eks_ebs_csi[0].name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonEBSCSIDriverPolicy"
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
  name     = local.eks_cluster_name
  role_arn = aws_iam_role.eks_cluster[0].arn
  version  = var.eks_version

  access_config {
    authentication_mode                         = "API"
    bootstrap_cluster_creator_admin_permissions = false
  }

  vpc_config {
    subnet_ids              = aws_subnet.eks_public[*].id
    endpoint_private_access = true
    endpoint_public_access  = true
    public_access_cidrs     = [var.eks_admin_cidr]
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

resource "aws_eks_access_entry" "admin" {
  count         = var.enable_eks ? 1 : 0
  cluster_name  = aws_eks_cluster.platform[0].name
  principal_arn = var.eks_admin_role_arn
  type          = "STANDARD"
}

resource "aws_eks_access_policy_association" "admin" {
  count         = var.enable_eks ? 1 : 0
  cluster_name  = aws_eks_cluster.platform[0].name
  principal_arn = var.eks_admin_role_arn
  policy_arn    = "arn:aws:eks::aws:cluster-access-policy/AmazonEKSClusterAdminPolicy"

  access_scope {
    type = "cluster"
  }

  depends_on = [aws_eks_access_entry.admin]
}

resource "aws_eks_node_group" "platform" {
  count           = var.enable_eks ? 1 : 0
  cluster_name    = aws_eks_cluster.platform[0].name
  node_group_name = "${local.eks_cluster_name}-nodes"
  node_role_arn   = aws_iam_role.eks_nodes[0].arn
  subnet_ids      = aws_subnet.eks_public[*].id
  instance_types  = ["c7i-flex.large"]
  ami_type        = "AL2023_x86_64_STANDARD"
  disk_size       = 20

  scaling_config {
    min_size     = 1
    desired_size = 1
    max_size     = 1
  }

  update_config {
    max_unavailable = 1
  }

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Short-lived EKS demo"
  }

  depends_on = [
    aws_route_table_association.eks_public,
    aws_iam_role_policy_attachment.eks_nodes_worker,
    aws_iam_role_policy_attachment.eks_nodes_cni,
    aws_iam_role_policy_attachment.eks_nodes_ecr
  ]
}

resource "aws_eks_addon" "pod_identity_agent" {
  count        = var.enable_eks ? 1 : 0
  cluster_name = aws_eks_cluster.platform[0].name
  addon_name   = "eks-pod-identity-agent"

  resolve_conflicts_on_create = "OVERWRITE"

  depends_on = [aws_eks_node_group.platform]
}

resource "aws_eks_addon" "ebs_csi" {
  count        = var.enable_eks ? 1 : 0
  cluster_name = aws_eks_cluster.platform[0].name
  addon_name   = "aws-ebs-csi-driver"

  pod_identity_association {
    service_account = "ebs-csi-controller-sa"
    role_arn        = aws_iam_role.eks_ebs_csi[0].arn
  }

  resolve_conflicts_on_create = "OVERWRITE"

  depends_on = [
    aws_eks_addon.pod_identity_agent,
    aws_iam_role_policy_attachment.eks_ebs_csi,
    aws_eks_node_group.platform
  ]
}

resource "aws_sqs_queue" "workflow_dead_letter" {
  for_each = var.enable_workflow_sqs ? local.workflow_namespace_by_environment : {}

  name                      = "${var.name_prefix}-workflows-${each.key}-dead-letter"
  message_retention_seconds = 1209600
  sqs_managed_sse_enabled   = true

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Dead-letter queue for durable workflows"
  }
}

resource "aws_sqs_queue" "workflow" {
  for_each = var.enable_workflow_sqs ? local.workflow_namespace_by_environment : {}

  name                       = "${var.name_prefix}-workflows-${each.key}"
  message_retention_seconds  = 345600
  visibility_timeout_seconds = 60
  sqs_managed_sse_enabled    = true
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.workflow_dead_letter[each.key].arn
    maxReceiveCount     = "5"
  })

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Independent durable workflow delivery"
  }
}

resource "aws_iam_role" "workflow_sqs" {
  for_each = var.enable_workflow_sqs ? local.workflow_namespace_by_environment : {}

  name = "${local.eks_cluster_name}-workflow-sqs-${each.key}"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Principal = {
        Service = "pods.eks.amazonaws.com"
      }
      Action = [
        "sts:AssumeRole",
        "sts:TagSession"
      ]
      Condition = {
        StringEquals = {
          "aws:RequestTag/eks-cluster-name"           = local.eks_cluster_name
          "aws:RequestTag/kubernetes-namespace"       = each.value
          "aws:RequestTag/kubernetes-service-account" = "pricing-shadow-lab"
        }
      }
    }]
  })

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Workflow SQS access for the ${each.key} pricing API"
  }
}

resource "aws_iam_role_policy" "workflow_sqs" {
  for_each = var.enable_workflow_sqs ? local.workflow_namespace_by_environment : {}

  name = "${local.eks_cluster_name}-workflow-sqs-${each.key}-queue-access"
  role = aws_iam_role.workflow_sqs[each.key].id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = [
        "sqs:ChangeMessageVisibility",
        "sqs:DeleteMessage",
        "sqs:GetQueueAttributes",
        "sqs:ReceiveMessage",
        "sqs:SendMessage"
      ]
      Resource = aws_sqs_queue.workflow[each.key].arn
    }]
  })
}

resource "aws_eks_pod_identity_association" "workflow_sqs" {
  for_each = var.enable_workflow_sqs ? local.workflow_namespace_by_environment : {}

  cluster_name    = local.eks_cluster_name
  namespace       = each.value
  service_account = "pricing-shadow-lab"
  role_arn        = aws_iam_role.workflow_sqs[each.key].arn

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Workflow SQS access for the pricing API"
  }

  depends_on = [
    aws_eks_addon.pod_identity_agent,
    aws_iam_role_policy.workflow_sqs
  ]
}
