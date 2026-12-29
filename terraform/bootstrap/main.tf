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
  eks_cluster_name = "${var.name_prefix}-platform"
  eks_cluster_arn = format(
    "arn:aws:eks:%s:%s:cluster/%s",
    var.aws_region,
    local.account_id,
    local.eks_cluster_name
  )
  eks_nodegroup_arn = format(
    "arn:aws:eks:%s:%s:nodegroup/%s/%s-nodes/*",
    var.aws_region,
    local.account_id,
    local.eks_cluster_name,
    local.eks_cluster_name
  )
  eks_access_entry_arn = format(
    "arn:aws:eks:%s:%s:access-entry/%s/*",
    var.aws_region,
    local.account_id,
    local.eks_cluster_name
  )
  eks_addon_arns = [
    format(
      "arn:aws:eks:%s:%s:addon/%s/aws-ebs-csi-driver/*",
      var.aws_region,
      local.account_id,
      local.eks_cluster_name
    ),
    format(
      "arn:aws:eks:%s:%s:addon/%s/eks-pod-identity-agent/*",
      var.aws_region,
      local.account_id,
      local.eks_cluster_name
    )
  ]
  eks_pod_identity_association_arn = format(
    "arn:aws:eks:%s:%s:podidentityassociation/%s/*",
    var.aws_region,
    local.account_id,
    local.eks_cluster_name
  )
  workflow_namespace_by_environment = {
    dev   = "pricing-dev"
    stage = "pricing-stage"
  }
  workflow_sqs_queue_arns_by_environment = {
    for environment in keys(local.workflow_namespace_by_environment) :
    environment => format(
      "arn:aws:sqs:%s:%s:%s-workflows-%s",
      var.aws_region,
      local.account_id,
      var.name_prefix,
      environment
    )
  }
  workflow_sqs_dead_letter_queue_arns_by_environment = {
    for environment in keys(local.workflow_namespace_by_environment) :
    environment => format(
      "arn:aws:sqs:%s:%s:%s-workflows-%s-dead-letter",
      var.aws_region,
      local.account_id,
      var.name_prefix,
      environment
    )
  }
  workflow_sqs_queue_arns = flatten([
    for environment in keys(local.workflow_namespace_by_environment) : [
      local.workflow_sqs_queue_arns_by_environment[environment],
      local.workflow_sqs_dead_letter_queue_arns_by_environment[environment]
    ]
  ])
  workflow_sqs_role_arns_by_environment = {
    for environment in keys(local.workflow_namespace_by_environment) :
    environment => format(
      "arn:aws:iam::%s:role/%s-workflow-sqs-%s",
      local.account_id,
      local.eks_cluster_name,
      environment
    )
  }
  workflow_sqs_role_arns = values(local.workflow_sqs_role_arns_by_environment)
  workflow_sqs_policy_arns_by_environment = {
    for environment in keys(local.workflow_namespace_by_environment) :
    environment => format(
      "arn:aws:iam::%s:policy/%s-workflow-sqs-%s",
      local.account_id,
      local.eks_cluster_name,
      environment
    )
  }
  workflow_sqs_policy_arns = values(local.workflow_sqs_policy_arns_by_environment)
  eks_ebs_csi_role_arn = format(
    "arn:aws:iam::%s:role/%s-ebs-csi",
    local.account_id,
    local.eks_cluster_name
  )
  eks_ebs_csi_policy_arn = (
    "arn:aws:iam::aws:policy/service-role/AmazonEBSCSIDriverPolicy"
  )
  eks_role_arns = [
    "arn:aws:iam::${local.account_id}:role/${local.eks_cluster_name}-cluster",
    "arn:aws:iam::${local.account_id}:role/${local.eks_cluster_name}-nodes"
  ]
  eks_nodegroup_service_linked_role_arn = format(
    "arn:aws:iam::%s:role/aws-service-role/eks-nodegroup.amazonaws.com/%s",
    local.account_id,
    "AWSServiceRoleForAmazonEKSNodegroup"
  )
  eks_managed_policy_arns = [
    "arn:aws:iam::aws:policy/AmazonEKSClusterPolicy",
    "arn:aws:iam::aws:policy/AmazonEKSWorkerNodePolicy",
    "arn:aws:iam::aws:policy/AmazonEKS_CNI_Policy",
    "arn:aws:iam::aws:policy/AmazonEC2ContainerRegistryReadOnly"
  ]
  eks_network_resource_arns = [
    "arn:aws:ec2:${var.aws_region}:${local.account_id}:vpc/*",
    "arn:aws:ec2:${var.aws_region}:${local.account_id}:subnet/*",
    "arn:aws:ec2:${var.aws_region}:${local.account_id}:internet-gateway/*",
    "arn:aws:ec2:${var.aws_region}:${local.account_id}:route-table/*"
  ]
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
        Sid    = "ReadEksAndVpcFoundation"
        Effect = "Allow"
        Action = [
          "ec2:DescribeAvailabilityZones",
          "ec2:DescribeInstances",
          "ec2:DescribeInternetGateways",
          "ec2:DescribeNetworkInterfaces",
          "ec2:DescribeRouteTables",
          "ec2:DescribeSecurityGroups",
          "ec2:DescribeSubnets",
          "ec2:DescribeTags",
          "ec2:DescribeVolumes",
          "ec2:DescribeVpcAttribute",
          "ec2:DescribeVpcs",
          "eks:DescribeAccessEntry",
          "eks:DescribeAddon",
          "eks:DescribePodIdentityAssociation",
          "eks:DescribeCluster",
          "eks:DescribeNodegroup",
          "eks:ListAccessEntries",
          "eks:ListAddons",
          "eks:ListAssociatedAccessPolicies",
          "eks:ListClusters",
          "eks:ListNodegroups",
          "eks:ListPodIdentityAssociations",
          "eks:ListTagsForResource"
        ]
        Resource = "*"
      },
      {
        Sid    = "ReadEksRolesAndKey"
        Effect = "Allow"
        Action = [
          "iam:GetRole",
          "iam:GetRolePolicy",
          "iam:GetPolicy",
          "iam:GetPolicyVersion",
          "iam:ListAttachedRolePolicies",
          "iam:ListRolePolicies",
          "iam:ListPolicyVersions",
          "kms:DescribeKey",
          "kms:GetKeyPolicy",
          "kms:GetKeyRotationStatus",
          "kms:ListResourceTags"
        ]
        Resource = concat(
          local.eks_role_arns,
          local.eks_managed_policy_arns,
          [local.eks_ebs_csi_role_arn],
          local.workflow_sqs_role_arns,
          local.workflow_sqs_policy_arns,
          [local.eks_ebs_csi_policy_arn],
          ["arn:aws:kms:${var.aws_region}:${local.account_id}:key/*"]
        )
      },
      {
        Sid      = "ListWorkflowSqsQueues"
        Effect   = "Allow"
        Action   = ["sqs:ListQueues"]
        Resource = "*"
      },
      {
        Sid      = "ReadWorkflowSqsQueues"
        Effect   = "Allow"
        Action   = ["sqs:GetQueueAttributes", "sqs:GetQueueUrl", "sqs:ListQueueTags"]
        Resource = local.workflow_sqs_queue_arns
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
        Sid      = "CreateTaggedEKSCluster"
        Effect   = "Allow"
        Action   = ["eks:CreateCluster"]
        Resource = local.eks_cluster_arn
        Condition = {
          StringEquals = {
            "aws:RequestedRegion"      = var.aws_region
            "aws:RequestTag/ManagedBy" = "Terraform"
            "aws:RequestTag/Purpose"   = "Personal learning environment"
          }
        }
      },
      {
        Sid    = "ManageEKSCluster"
        Effect = "Allow"
        Action = [
          "eks:DeleteCluster",
          "eks:DescribeCluster",
          "eks:TagResource",
          "eks:UntagResource",
          "eks:UpdateClusterConfig",
          "eks:UpdateClusterVersion"
        ]
        Resource = local.eks_cluster_arn
      },
      {
        Sid    = "CreateTaggedEKSNodegroup"
        Effect = "Allow"
        Action = ["eks:CreateNodegroup"]
        Resource = [
          local.eks_cluster_arn,
          local.eks_nodegroup_arn
        ]
        Condition = {
          StringEquals = {
            "aws:RequestTag/ManagedBy" = "Terraform"
            "aws:RequestTag/Purpose"   = "Short-lived EKS demo"
          }
        }
      },
      {
        Sid    = "ManageEKSNodegroup"
        Effect = "Allow"
        Action = [
          "eks:DeleteNodegroup",
          "eks:DescribeNodegroup",
          "eks:TagResource",
          "eks:UntagResource",
          "eks:UpdateNodegroupConfig"
        ]
        Resource = [
          local.eks_cluster_arn,
          local.eks_nodegroup_arn
        ]
      },
      {
        Sid    = "ManageEKSAccessEntries"
        Effect = "Allow"
        Action = [
          "eks:AssociateAccessPolicy",
          "eks:CreateAccessEntry",
          "eks:DeleteAccessEntry",
          "eks:DescribeAccessEntry",
          "eks:DisassociateAccessPolicy",
          "eks:ListAccessEntries",
          "eks:ListAssociatedAccessPolicies"
        ]
        Resource = [
          local.eks_cluster_arn,
          local.eks_access_entry_arn
        ]
      },
      {
        Sid    = "ReadEKSNetwork"
        Effect = "Allow"
        Action = [
          "ec2:DescribeAvailabilityZones",
          "ec2:DescribeInternetGateways",
          "ec2:DescribeNetworkInterfaces",
          "ec2:DescribeRouteTables",
          "ec2:DescribeSecurityGroups",
          "ec2:DescribeSubnets",
          "ec2:DescribeTags",
          "ec2:DescribeVpcAttribute",
          "ec2:DescribeVpcs",
          "eks:DescribeAccessEntry",
          "eks:DescribeCluster",
          "eks:DescribeNodegroup",
          "eks:ListAccessEntries",
          "eks:ListAssociatedAccessPolicies",
          "eks:ListClusters",
          "eks:ListNodegroups",
          "eks:ListTagsForResource"
        ]
        Resource = "*"
      },
      {
        Sid      = "ReadEKSNodegroupServiceLinkedRole"
        Effect   = "Allow"
        Action   = ["iam:GetRole"]
        Resource = local.eks_nodegroup_service_linked_role_arn
      },
      {
        Sid    = "CreateTaggedEKSNetwork"
        Effect = "Allow"
        Action = [
          "ec2:CreateInternetGateway",
          "ec2:CreateVpc"
        ]
        Resource = [
          "arn:aws:ec2:${var.aws_region}:${local.account_id}:vpc/*",
          "arn:aws:ec2:${var.aws_region}:${local.account_id}:internet-gateway/*"
        ]
        Condition = {
          StringEquals = {
            "aws:RequestedRegion"      = var.aws_region
            "aws:RequestTag/ManagedBy" = "Terraform"
            "aws:RequestTag/Purpose"   = "Short-lived EKS demo"
          }
        }
      },
      {
        Sid    = "CreateSubnetAndRouteTableInManagedVpc"
        Effect = "Allow"
        Action = [
          "ec2:CreateRouteTable",
          "ec2:CreateSubnet"
        ]
        Resource = "arn:aws:ec2:${var.aws_region}:${local.account_id}:vpc/*"
        Condition = {
          StringEquals = {
            "aws:RequestedRegion"       = var.aws_region
            "aws:ResourceTag/ManagedBy" = "Terraform"
            "aws:ResourceTag/Name"      = "${local.eks_cluster_name}-vpc"
            "aws:ResourceTag/Purpose"   = "Short-lived EKS demo"
          }
        }
      },
      {
        Sid    = "CreateTaggedEKSNetworkChildren"
        Effect = "Allow"
        Action = [
          "ec2:CreateRouteTable",
          "ec2:CreateSubnet"
        ]
        Resource = [
          "arn:aws:ec2:${var.aws_region}:${local.account_id}:route-table/*",
          "arn:aws:ec2:${var.aws_region}:${local.account_id}:subnet/*"
        ]
        Condition = {
          StringEquals = {
            "aws:RequestedRegion"      = var.aws_region
            "aws:RequestTag/ManagedBy" = "Terraform"
            "aws:RequestTag/Purpose"   = "Short-lived EKS demo"
          }
          StringLike = {
            "aws:RequestTag/Name" = "${local.eks_cluster_name}-public*"
          }
        }
      },
      {
        Sid    = "ManageTaggedEKSNetwork"
        Effect = "Allow"
        Action = [
          "ec2:AssociateRouteTable",
          "ec2:AttachInternetGateway",
          "ec2:CreateRoute",
          "ec2:DeleteInternetGateway",
          "ec2:DeleteRoute",
          "ec2:DeleteRouteTable",
          "ec2:DeleteSubnet",
          "ec2:DeleteVpc",
          "ec2:DetachInternetGateway",
          "ec2:DisassociateRouteTable",
          "ec2:ModifySubnetAttribute",
          "ec2:ModifyVpcAttribute"
        ]
        Resource = local.eks_network_resource_arns
        Condition = {
          StringEquals = {
            "aws:RequestedRegion"       = var.aws_region
            "aws:ResourceTag/ManagedBy" = "Terraform"
          }
        }
      },
      {
        Sid      = "TagEKSNetworkResources"
        Effect   = "Allow"
        Action   = ["ec2:CreateTags"]
        Resource = local.eks_network_resource_arns
        Condition = {
          StringEquals = {
            "aws:RequestedRegion"      = var.aws_region
            "aws:RequestTag/ManagedBy" = "Terraform"
            "aws:RequestTag/Purpose"   = "Short-lived EKS demo"
            "ec2:CreateAction" = [
              "CreateVpc",
              "CreateSubnet",
              "CreateRouteTable",
              "CreateInternetGateway"
            ]
          }
          "ForAllValues:StringEquals" = {
            "aws:TagKeys" = [
              "ManagedBy",
              "Name",
              "Purpose",
              "kubernetes.io/cluster/${local.eks_cluster_name}",
              "kubernetes.io/role/elb"
            ]
          }
        }
      },
      {
        Sid      = "CreateTaggedEKSNodeRoles"
        Effect   = "Allow"
        Action   = ["iam:CreateRole"]
        Resource = local.eks_role_arns
        Condition = {
          StringEquals = {
            "aws:RequestTag/ManagedBy" = "Terraform"
          }
        }
      },
      {
        Sid    = "ManageEKSNodeRoles"
        Effect = "Allow"
        Action = [
          "iam:DeleteRole",
          "iam:GetRole",
          "iam:ListAttachedRolePolicies",
          "iam:ListRolePolicies",
          "iam:TagRole",
          "iam:UntagRole",
          "iam:UpdateAssumeRolePolicy"
        ]
        Resource = local.eks_role_arns
      },
      {
        Sid    = "AttachEKSManagedPolicies"
        Effect = "Allow"
        Action = [
          "iam:AttachRolePolicy",
          "iam:DetachRolePolicy"
        ]
        Resource = local.eks_role_arns
        Condition = {
          ArnEquals = {
            "iam:PolicyARN" = local.eks_managed_policy_arns
          }
        }
      },
      {
        Sid      = "PassEKSRolesToEKS"
        Effect   = "Allow"
        Action   = ["iam:PassRole"]
        Resource = local.eks_role_arns
        Condition = {
          StringEquals = {
            "iam:PassedToService" = "eks.amazonaws.com"
          }
        }
      },
      {
        Sid      = "CreateEKSServiceLinkedRoles"
        Effect   = "Allow"
        Action   = ["iam:CreateServiceLinkedRole"]
        Resource = "*"
        Condition = {
          StringEquals = {
            "iam:AWSServiceName" = [
              "eks.amazonaws.com",
              "eks-nodegroup.amazonaws.com"
            ]
          }
        }
      },
      {
        Sid      = "CreateTaggedEKSKMSKey"
        Effect   = "Allow"
        Action   = ["kms:CreateKey"]
        Resource = "*"
        Condition = {
          StringEquals = {
            "aws:RequestedRegion"      = var.aws_region
            "aws:RequestTag/ManagedBy" = "Terraform"
            "aws:RequestTag/Purpose"   = "EKS secret encryption"
          }
        }
      },
      {
        Sid    = "ManageTaggedEKSKMSKey"
        Effect = "Allow"
        Action = [
          "kms:CancelKeyDeletion",
          "kms:DescribeKey",
          "kms:EnableKeyRotation",
          "kms:GetKeyPolicy",
          "kms:GetKeyRotationStatus",
          "kms:ListGrants",
          "kms:ListResourceTags",
          "kms:PutKeyPolicy",
          "kms:RevokeGrant",
          "kms:ScheduleKeyDeletion",
          "kms:TagResource",
          "kms:UntagResource"
        ]
        Resource = "arn:aws:kms:${var.aws_region}:${local.account_id}:key/*"
        Condition = {
          StringEquals = {
            "aws:ResourceTag/ManagedBy" = "Terraform"
          }
        }
      },
      {
        Sid      = "CreateEKSKMSGrantsForAwsResources"
        Effect   = "Allow"
        Action   = ["kms:CreateGrant"]
        Resource = "arn:aws:kms:${var.aws_region}:${local.account_id}:key/*"
        Condition = {
          Bool = {
            "kms:GrantIsForAWSResource" = "true"
          }
          StringEquals = {
            "aws:ResourceTag/ManagedBy" = "Terraform"
          }
        }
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

resource "aws_iam_policy" "terraform_apply_eks_addons" {
  name        = "${var.name_prefix}-github-terraform-apply-eks-addons"
  description = "Scoped EKS add-on and Pod Identity permissions."
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid    = "ManageEKSAddons"
        Effect = "Allow"
        Action = [
          "eks:CreateAddon",
          "eks:DeleteAddon",
          "eks:DescribeAddon",
          "eks:UpdateAddon"
        ]
        Resource = concat(
          [local.eks_cluster_arn],
          local.eks_addon_arns
        )
      },
      {
        Sid    = "ManageEKSAddonPodIdentity"
        Effect = "Allow"
        Action = [
          "eks:CreatePodIdentityAssociation",
          "eks:DeletePodIdentityAssociation",
          "eks:DescribePodIdentityAssociation",
          "eks:ListPodIdentityAssociations"
        ]
        Resource = [
          local.eks_cluster_arn,
          local.eks_pod_identity_association_arn
        ]
      },
      {
        Sid      = "CreateTaggedEKSAddonRole"
        Effect   = "Allow"
        Action   = ["iam:CreateRole"]
        Resource = local.eks_ebs_csi_role_arn
        Condition = {
          StringEquals = {
            "aws:RequestTag/ManagedBy" = "Terraform"
          }
        }
      },
      {
        Sid    = "ManageEKSAddonRole"
        Effect = "Allow"
        Action = [
          "iam:DeleteRole",
          "iam:GetRole",
          "iam:ListAttachedRolePolicies",
          "iam:ListRolePolicies",
          "iam:TagRole",
          "iam:UntagRole",
          "iam:UpdateAssumeRolePolicy"
        ]
        Resource = local.eks_ebs_csi_role_arn
      },
      {
        Sid    = "AttachEBSCSIPolicy"
        Effect = "Allow"
        Action = [
          "iam:AttachRolePolicy",
          "iam:DetachRolePolicy"
        ]
        Resource = local.eks_ebs_csi_role_arn
        Condition = {
          ArnEquals = {
            "iam:PolicyARN" = local.eks_ebs_csi_policy_arn
          }
        }
      },
      {
        Sid      = "PassEBSCSIRoleToPods"
        Effect   = "Allow"
        Action   = ["iam:PassRole"]
        Resource = local.eks_ebs_csi_role_arn
        Condition = {
          StringEquals = {
            "iam:PassedToService" = "pods.eks.amazonaws.com"
          }
        }
      }
    ]
  })
}

resource "aws_iam_role_policy_attachment" "terraform_apply_eks_addons" {
  role       = aws_iam_role.terraform_apply.name
  policy_arn = aws_iam_policy.terraform_apply_eks_addons.arn
}

resource "aws_iam_policy" "terraform_apply_workflow_sqs" {
  name        = "${var.name_prefix}-github-terraform-apply-workflow-sqs"
  description = "Scoped workflow SQS and EKS Pod Identity permissions."
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid    = "ManageWorkflowSqsQueues"
        Effect = "Allow"
        Action = [
          "sqs:CreateQueue",
          "sqs:DeleteQueue",
          "sqs:GetQueueAttributes",
          "sqs:GetQueueUrl",
          "sqs:ListQueueTags",
          "sqs:SetQueueAttributes",
          "sqs:TagQueue",
          "sqs:UntagQueue"
        ]
        Resource = local.workflow_sqs_queue_arns
      },
      {
        Sid      = "ListWorkflowSqsQueues"
        Effect   = "Allow"
        Action   = ["sqs:ListQueues"]
        Resource = "*"
      },
      {
        Sid    = "ManageWorkflowSqsPodIdentity"
        Effect = "Allow"
        Action = [
          "eks:CreatePodIdentityAssociation",
          "eks:DeletePodIdentityAssociation",
          "eks:DescribePodIdentityAssociation",
          "eks:ListPodIdentityAssociations",
          "eks:TagResource",
          "eks:UntagResource"
        ]
        Resource = [
          local.eks_cluster_arn,
          local.eks_pod_identity_association_arn
        ]
      },
      {
        Sid      = "ReadWorkflowSqsRoleAttachments"
        Effect   = "Allow"
        Action   = ["iam:GetRole", "iam:ListAttachedRolePolicies"]
        Resource = local.workflow_sqs_role_arns
      },
      {
        Sid    = "AttachApprovedWorkflowSqsPolicies"
        Effect = "Allow"
        Action = [
          "iam:AttachRolePolicy",
          "iam:DetachRolePolicy"
        ]
        Resource = local.workflow_sqs_role_arns
        Condition = {
          ArnEquals = {
            "iam:PolicyARN" = local.workflow_sqs_policy_arns
          }
        }
      },
      {
        Sid      = "PassWorkflowSqsRoleToPods"
        Effect   = "Allow"
        Action   = ["iam:PassRole"]
        Resource = local.workflow_sqs_role_arns
        Condition = {
          StringEquals = {
            "iam:PassedToService" = "pods.eks.amazonaws.com"
          }
        }
      }
    ]
  })
}

resource "aws_iam_role_policy_attachment" "terraform_apply_workflow_sqs" {
  role       = aws_iam_role.terraform_apply.name
  policy_arn = aws_iam_policy.terraform_apply_workflow_sqs.arn
}

resource "aws_iam_role" "workflow_sqs" {
  for_each = local.workflow_namespace_by_environment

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

resource "aws_iam_policy" "workflow_sqs" {
  for_each = local.workflow_namespace_by_environment

  name        = "${local.eks_cluster_name}-workflow-sqs-${each.key}"
  description = "Read and publish workflow messages for the ${each.key} API."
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
      Resource = local.workflow_sqs_queue_arns_by_environment[each.key]
    }]
  })

  tags = {
    ManagedBy = "Terraform"
    Purpose   = "Workflow SQS access for the ${each.key} pricing API"
  }
}

resource "aws_iam_role_policy_attachment" "workflow_sqs" {
  for_each = local.workflow_namespace_by_environment

  role       = aws_iam_role.workflow_sqs[each.key].name
  policy_arn = aws_iam_policy.workflow_sqs[each.key].arn
}
