mock_provider "aws" {
  mock_data "aws_availability_zones" {
    defaults = {
      names = ["eu-north-1a", "eu-north-1b"]
      state = "available"
    }
  }
}

run "ecr_is_immutable_scanned_and_storage_bounded" {
  command = plan

  variables {
    aws_region                 = "eu-central-1"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
    github_oidc_provider_arn   = ""
    enable_github_actions_role = false
    enable_eks                 = false
  }

  assert {
    condition     = aws_ecr_repository.application.image_tag_mutability == "IMMUTABLE"
    error_message = "The application repository must use immutable image tags."
  }

  assert {
    condition     = aws_ecr_repository.application.image_scanning_configuration[0].scan_on_push
    error_message = "Image vulnerability scanning must run on push."
  }

  assert {
    condition = (
      aws_ecr_repository.application.encryption_configuration[0].encryption_type
      == "AES256"
    )
    error_message = "ECR image storage must be encrypted."
  }

  assert {
    condition = length(
      jsondecode(aws_ecr_lifecycle_policy.application.policy).rules
    ) == 2
    error_message = "ECR retention must use separate tagged and untagged rules."
  }

  assert {
    condition = one([
      for rule in jsondecode(aws_ecr_lifecycle_policy.application.policy).rules :
      rule.selection.countNumber
      if rule.selection.tagStatus == "untagged"
    ]) == 3
    error_message = "ECR must retain no more than three untagged images."
  }

  assert {
    condition = one([
      for rule in jsondecode(aws_ecr_lifecycle_policy.application.policy).rules :
      rule.selection.countNumber
      if rule.selection.tagStatus == "tagged"
    ]) == 10
    error_message = "ECR must retain the ten newest tagged images."
  }

  assert {
    condition = one([
      for rule in jsondecode(aws_ecr_lifecycle_policy.application.policy).rules :
      rule.selection.tagPatternList
      if rule.selection.tagStatus == "tagged"
    ]) == ["*"]
    error_message = "The tagged-image rule must apply to all tags."
  }

  assert {
    condition = alltrue([
      for rule in jsondecode(aws_ecr_lifecycle_policy.application.policy).rules :
      rule.selection.countType == "imageCountMoreThan"
    ])
    error_message = "ECR retention must keep the newest images by count."
  }

  assert {
    condition     = length(aws_eks_cluster.platform) == 0
    error_message = "The paid EKS control plane must be disabled by default."
  }
}

run "github_oidc_trust_is_limited_to_the_main_branch" {
  command = plan

  variables {
    aws_region                 = "eu-central-1"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
    github_repository_id       = "1234567890"
    github_repository_owner_id = "12345678"
    github_oidc_provider_arn = join("", [
      "arn:aws:iam::123456789012:",
      "oidc-provider/token.actions.githubusercontent.com"
    ])
    enable_github_actions_role = true
    enable_eks                 = false
  }

  override_resource {
    target          = aws_ecr_repository.application
    override_during = plan
    values = {
      arn = "arn:aws:ecr:eu-central-1:123456789012:repository/pricing-lab/pricing-shadow-lab"
    }
  }

  assert {
    condition = strcontains(
      aws_iam_role.github_actions[0].assume_role_policy,
      join("", [
        "repo:Vladyslove@12345678/pricing-shadow-lab-sandbox@1234567890:",
        "ref:refs/heads/main"
      ])
    )
    error_message = "GitHub Actions trust must be restricted to the main branch."
  }

  assert {
    condition = contains(
      jsondecode(local.ecr_push_policy).Statement[1].Action,
      "ecr:BatchGetImage"
    )
    error_message = "The publisher role must read existing ECR manifests."
  }
}

run "enabled_eks_uses_allowlisted_admin_access_and_one_node_group" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
    github_oidc_provider_arn   = ""
    eks_admin_cidr             = "203.0.113.42/32"
    eks_admin_role_arn         = "arn:aws:iam::123456789012:role/pricing-lab-eks-admin"
    enable_github_actions_role = false
    enable_eks                 = true
  }

  assert {
    condition     = aws_eks_cluster.platform[0].vpc_config[0].endpoint_public_access
    error_message = "The EKS API must be reachable to the allowlisted operator."
  }

  assert {
    condition = contains(
      aws_eks_cluster.platform[0].vpc_config[0].public_access_cidrs,
      "203.0.113.42/32"
    )
    error_message = "The EKS public endpoint must allow only the operator's /32."
  }

  assert {
    condition = (
      aws_eks_cluster.platform[0].access_config[0].authentication_mode == "API" &&
      aws_eks_cluster.platform[0].access_config[0].bootstrap_cluster_creator_admin_permissions
      == false
    )
    error_message = "EKS access must be explicitly granted through access entries."
  }

  assert {
    condition     = aws_eks_cluster.platform[0].vpc_config[0].endpoint_private_access
    error_message = "Nodes must access the EKS API through the private endpoint."
  }

  assert {
    condition     = length(aws_subnet.eks_public) == 2
    error_message = "The EKS demo VPC must span two public availability zones."
  }

  assert {
    condition     = aws_vpc.eks[0].cidr_block == "10.40.0.0/16"
    error_message = "The EKS demo VPC must use the dedicated CIDR block."
  }

  assert {
    condition = (
      aws_eks_node_group.platform[0].scaling_config[0].min_size == 1 &&
      aws_eks_node_group.platform[0].scaling_config[0].desired_size == 1 &&
      aws_eks_node_group.platform[0].scaling_config[0].max_size == 1
    )
    error_message = "The short-lived demo must use a single bounded worker node."
  }

  assert {
    condition = contains(
      aws_eks_node_group.platform[0].instance_types,
      "c7i-flex.large"
    )
    error_message = "The first demo node must use the Free Tier eligible x86 instance type."
  }

  assert {
    condition = (
      aws_eks_addon.pod_identity_agent[0].addon_name == "eks-pod-identity-agent" &&
      aws_eks_addon.ebs_csi[0].addon_name == "aws-ebs-csi-driver" &&
      one(aws_eks_addon.ebs_csi[0].pod_identity_association).service_account ==
      "ebs-csi-controller-sa"
    )
    error_message = "EBS CSI must use its dedicated EKS Pod Identity role."
  }

  assert {
    condition = (
      aws_iam_role.eks_ebs_csi[0].name == "pricing-lab-platform-ebs-csi" &&
      strcontains(
        aws_iam_role.eks_ebs_csi[0].assume_role_policy,
        "pods.eks.amazonaws.com"
      ) &&
      strcontains(
        aws_iam_role_policy_attachment.eks_ebs_csi[0].policy_arn,
        "AmazonEBSCSIDriverPolicy"
      )
    )
    error_message = "EBS CSI permissions must use a dedicated Pod Identity role."
  }

  assert {
    condition     = aws_eks_access_entry.admin[0].principal_arn == var.eks_admin_role_arn
    error_message = "Kubernetes admin access must map to the configured IAM role."
  }

  assert {
    condition = (
      aws_eks_access_policy_association.admin[0].policy_arn
      == "arn:aws:eks::aws:cluster-access-policy/AmazonEKSClusterAdminPolicy"
    )
    error_message = "The configured EKS admin role must receive cluster-scoped access."
  }
}

run "workflow_sqs_is_disabled_by_default" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
    github_oidc_provider_arn   = ""
    eks_admin_cidr             = "203.0.113.42/32"
    eks_admin_role_arn         = "arn:aws:iam::123456789012:role/pricing-lab-eks-admin"
    enable_github_actions_role = false
    enable_eks                 = true
    enable_workflow_sqs        = false
  }

  assert {
    condition = (
      length(aws_sqs_queue.workflow) == 0 &&
      length(aws_sqs_queue.workflow_dead_letter) == 0 &&
      length(aws_iam_role.workflow_sqs) == 0 &&
      length(aws_eks_pod_identity_association.workflow_sqs) == 0
    )
    error_message = "Workflow SQS resources must be disabled unless explicitly enabled."
  }
}

run "workflow_sqs_uses_a_bounded_dlq_and_namespace_scoped_pod_identity" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
    github_oidc_provider_arn   = ""
    eks_admin_cidr             = "203.0.113.42/32"
    eks_admin_role_arn         = "arn:aws:iam::123456789012:role/pricing-lab-eks-admin"
    enable_github_actions_role = false
    enable_eks                 = true
    enable_workflow_sqs        = true
  }

  override_resource {
    target          = aws_sqs_queue.workflow
    override_during = plan
    values = {
      arn = "arn:aws:sqs:eu-north-1:123456789012:pricing-lab-workflows"
    }
  }

  override_resource {
    target          = aws_sqs_queue.workflow_dead_letter
    override_during = plan
    values = {
      arn = "arn:aws:sqs:eu-north-1:123456789012:pricing-lab-workflows-dead-letter"
    }
  }

  override_resource {
    target          = aws_iam_role.workflow_sqs
    override_during = plan
    values = {
      arn = "arn:aws:iam::123456789012:role/pricing-lab-platform-workflow-sqs"
    }
  }

  override_resource {
    target          = aws_iam_role.eks_cluster
    override_during = plan
    values = {
      arn = "arn:aws:iam::123456789012:role/pricing-lab-platform-cluster"
    }
  }

  assert {
    condition = (
      aws_sqs_queue.workflow["dev"].name == "pricing-lab-workflows-dev" &&
      aws_sqs_queue.workflow["stage"].name == "pricing-lab-workflows-stage" &&
      aws_sqs_queue.workflow["dev"].visibility_timeout_seconds == 60 &&
      aws_sqs_queue.workflow["dev"].sqs_managed_sse_enabled
    )
    error_message = "Dev and stage must have separate encrypted workflow queues."
  }

  assert {
    condition = (
      aws_sqs_queue.workflow_dead_letter["dev"].name
      == "pricing-lab-workflows-dev-dead-letter" &&
      aws_sqs_queue.workflow_dead_letter["stage"].name
      == "pricing-lab-workflows-stage-dead-letter" &&
      aws_sqs_queue.workflow_dead_letter["dev"].message_retention_seconds == 1209600
    )
    error_message = "Each environment must have a fourteen-day workflow DLQ."
  }

  assert {
    condition = (
      jsondecode(aws_sqs_queue.workflow["dev"].redrive_policy).deadLetterTargetArn
      == aws_sqs_queue.workflow_dead_letter["dev"].arn &&
      jsondecode(aws_sqs_queue.workflow["stage"].redrive_policy).deadLetterTargetArn
      == aws_sqs_queue.workflow_dead_letter["stage"].arn &&
      jsondecode(aws_sqs_queue.workflow["dev"].redrive_policy).maxReceiveCount == "5"
    )
    error_message = "Each source queue must redrive to its environment-specific DLQ."
  }

  assert {
    condition = (
      aws_iam_role.workflow_sqs["dev"].name
      == "pricing-lab-platform-workflow-sqs-dev" &&
      aws_iam_role.workflow_sqs["stage"].name
      == "pricing-lab-platform-workflow-sqs-stage" &&
      strcontains(
        aws_iam_role.workflow_sqs["dev"].assume_role_policy,
        "pricing-dev"
      ) &&
      strcontains(
        aws_iam_role.workflow_sqs["stage"].assume_role_policy,
        "pricing-stage"
      )
    )
    error_message = "Each service account must have an environment-specific Pod Identity role."
  }

  assert {
    condition = (
      jsondecode(aws_iam_role_policy.workflow_sqs["dev"].policy).Statement[0].Resource
      == aws_sqs_queue.workflow["dev"].arn &&
      jsondecode(aws_iam_role_policy.workflow_sqs["stage"].policy).Statement[0].Resource
      == aws_sqs_queue.workflow["stage"].arn
    )
    error_message = "Each environment role must access only its own source queue."
  }

  assert {
    condition = (
      aws_eks_pod_identity_association.workflow_sqs["dev"].service_account
      == "pricing-shadow-lab" &&
      aws_eks_pod_identity_association.workflow_sqs["dev"].namespace == "pricing-dev" &&
      aws_eks_pod_identity_association.workflow_sqs["dev"].role_arn
      == aws_iam_role.workflow_sqs["dev"].arn &&
      aws_eks_pod_identity_association.workflow_sqs["stage"].service_account
      == "pricing-shadow-lab" &&
      aws_eks_pod_identity_association.workflow_sqs["stage"].namespace == "pricing-stage" &&
      aws_eks_pod_identity_association.workflow_sqs["stage"].role_arn
      == aws_iam_role.workflow_sqs["stage"].arn
    )
    error_message = "Both namespaces must bind the app service account to the queue role."
  }
}

run "workflow_sqs_cannot_be_enabled_without_eks" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
    github_oidc_provider_arn   = ""
    enable_github_actions_role = false
    enable_eks                 = false
    enable_workflow_sqs        = true
  }

  expect_failures = [var.enable_workflow_sqs]
}
