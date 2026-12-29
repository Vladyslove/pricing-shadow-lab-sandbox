mock_provider "aws" {
  mock_data "aws_caller_identity" {
    defaults = {
      account_id = "123456789012"
    }
  }

  mock_resource "aws_iam_policy" {
    defaults = {
      arn = "arn:aws:iam::123456789012:policy/pricing-lab-github-terraform-apply-eks-addons"
    }
  }
}

run "terraform_state_is_private_versioned_and_encrypted" {
  command = apply

  variables {
    aws_region                 = "eu-north-1"
    expected_account_id        = "123456789012"
    github_repository_id       = "1234567890"
    github_repository_owner_id = "12345678"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
  }

  assert {
    condition     = aws_s3_bucket.terraform_state.force_destroy == false
    error_message = "The state bucket must not delete its objects automatically."
  }

  assert {
    condition = (
      aws_s3_bucket_public_access_block.terraform_state.block_public_acls &&
      aws_s3_bucket_public_access_block.terraform_state.block_public_policy &&
      aws_s3_bucket_public_access_block.terraform_state.ignore_public_acls &&
      aws_s3_bucket_public_access_block.terraform_state.restrict_public_buckets
    )
    error_message = "All public access to the state bucket must be blocked."
  }

  assert {
    condition = (
      aws_s3_bucket_versioning.terraform_state.versioning_configuration[0].status
      == "Enabled"
    )
    error_message = "Terraform state versioning must be enabled."
  }

  assert {
    condition = strcontains(
      jsonencode(aws_s3_bucket_server_side_encryption_configuration.terraform_state),
      "AES256"
    )
    error_message = "Terraform state must use server-side encryption."
  }
}

run "github_roles_are_scoped_to_named_environments" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    expected_account_id        = "123456789012"
    github_repository_id       = "1234567890"
    github_repository_owner_id = "12345678"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
  }

  assert {
    condition = strcontains(
      aws_iam_role.terraform_plan.assume_role_policy,
      join("", [
        "repo:Vladyslove@12345678/pricing-shadow-lab-sandbox@1234567890:",
        "environment:aws-terraform-plan"
      ])
    )
    error_message = "The plan role must trust only the plan environment."
  }

  assert {
    condition = strcontains(
      aws_iam_role.terraform_apply.assume_role_policy,
      join("", [
        "repo:Vladyslove@12345678/pricing-shadow-lab-sandbox@1234567890:",
        "environment:aws-terraform-apply"
      ])
    )
    error_message = "The apply role must trust only the protected apply environment."
  }

  assert {
    condition = strcontains(
      aws_iam_role.terraform_plan.assume_role_policy,
      "sts.amazonaws.com"
    )
    error_message = "The GitHub OIDC audience must be restricted to AWS STS."
  }
}

run "plan_role_cannot_mutate_ecr" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    expected_account_id        = "123456789012"
    github_repository_id       = "1234567890"
    github_repository_owner_id = "12345678"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
  }

  assert {
    condition = strcontains(
      aws_iam_role_policy.terraform_plan.policy,
      "ecr:DescribeRepositories"
    )
    error_message = "The plan role must be able to inspect ECR repositories."
  }

  assert {
    condition = !strcontains(
      aws_iam_role_policy.terraform_plan.policy,
      "ecr:CreateRepository"
    )
    error_message = "The plan role must not create ECR repositories."
  }

  assert {
    condition = strcontains(
      aws_iam_role_policy.terraform_apply.policy,
      "ecr:CreateRepository"
    )
    error_message = "The apply role must create only explicitly authorized changes."
  }

  assert {
    condition = (
      strcontains(aws_iam_role_policy.terraform_plan.policy, "eks:DescribeCluster") &&
      strcontains(aws_iam_role_policy.terraform_plan.policy, "ec2:DescribeVpcs") &&
      !strcontains(aws_iam_role_policy.terraform_plan.policy, "eks:CreateCluster") &&
      !strcontains(aws_iam_role_policy.terraform_plan.policy, "ec2:CreateVpc") &&
      strcontains(aws_iam_role_policy.terraform_apply.policy, "eks:CreateCluster") &&
      strcontains(aws_iam_role_policy.terraform_apply.policy, "eks:CreateNodegroup") &&
      strcontains(
        aws_iam_role_policy.terraform_apply.policy,
        "eks-nodegroup.amazonaws.com"
      ) &&
      strcontains(aws_iam_role_policy.terraform_apply.policy, "ec2:CreateVpc") &&
      strcontains(aws_iam_role_policy.terraform_apply.policy, "iam:PassRole") &&
      !strcontains(aws_iam_role_policy.terraform_apply.policy, "ec2:*") &&
      !strcontains(aws_iam_role_policy.terraform_apply.policy, "eks:*")
    )
    error_message = "Only the apply role may create the EKS platform foundation."
  }

  assert {
    condition = (
      length(aws_iam_role_policy.terraform_plan.policy) < 10000 &&
      length(aws_iam_role_policy.terraform_apply.policy) < 10000 &&
      length(aws_iam_policy.terraform_apply_eks_addons.policy) < 6000 &&
      aws_iam_role_policy_attachment.terraform_apply_eks_addons.role ==
      aws_iam_role.terraform_apply.name
    )
    error_message = "Scoped IAM policy sizes and role attachment must remain valid."
  }
}

run "plan_role_cannot_write_terraform_state" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    expected_account_id        = "123456789012"
    github_repository_id       = "1234567890"
    github_repository_owner_id = "12345678"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
  }

  assert {
    condition = alltrue([
      for statement in jsondecode(aws_iam_role_policy.terraform_plan.policy).Statement :
      statement.Sid != "ReadFoundationState" ||
      !contains(statement.Action, "s3:PutObject")
    ])
    error_message = "The plan role must not write the Terraform state object."
  }
}

run "ec2_create_action_is_limited_to_create_tags" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    expected_account_id        = "123456789012"
    github_repository_id       = "1234567890"
    github_repository_owner_id = "12345678"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
  }

  assert {
    condition = alltrue([
      for statement in jsondecode(aws_iam_role_policy.terraform_apply.policy).Statement :
      !contains(statement.Action, "ec2:CreateVpc") ||
      !contains(keys(try(statement.Condition.StringEquals, {})), "ec2:CreateAction")
    ])
    error_message = "ec2:CreateAction must not gate EC2 resource creation calls."
  }

  assert {
    condition = alltrue([
      for statement in jsondecode(aws_iam_role_policy.terraform_apply.policy).Statement :
      !contains(statement.Action, "ec2:CreateTags") ||
      alltrue([
        for action in [
          "CreateVpc",
          "CreateSubnet",
          "CreateRouteTable",
          "CreateInternetGateway"
        ] :
        contains(
          try(statement.Condition.StringEquals["ec2:CreateAction"], []),
          action
        )
      ])
    ])
    error_message = "Tag permissions must be limited to tags applied during creation."
  }

  assert {
    condition = alltrue([
      for statement in jsondecode(aws_iam_role_policy.terraform_apply.policy).Statement :
      !contains(statement.Action, "ec2:CreateTags") ||
      alltrue([
        for tag_key in [
          "Name",
          "ManagedBy",
          "Purpose",
          "kubernetes.io/cluster/pricing-lab-platform",
          "kubernetes.io/role/elb"
        ] :
        contains(
          try(statement.Condition["ForAllValues:StringEquals"]["aws:TagKeys"], []),
          tag_key
        )
      ])
    ])
    error_message = "Subnet tag restrictions must allow all required Kubernetes tags."
  }
}

run "subnets_and_route_tables_require_a_tagged_vpc" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    expected_account_id        = "123456789012"
    github_repository_id       = "1234567890"
    github_repository_owner_id = "12345678"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(aws_iam_role_policy.terraform_apply.policy).Statement :
      statement.Sid == "CreateSubnetAndRouteTableInManagedVpc" &&
      contains(statement.Action, "ec2:CreateSubnet") &&
      contains(statement.Action, "ec2:CreateRouteTable") &&
      statement.Resource == "arn:aws:ec2:eu-north-1:123456789012:vpc/*" &&
      statement.Condition.StringEquals["aws:ResourceTag/ManagedBy"] == "Terraform" &&
      statement.Condition.StringEquals["aws:ResourceTag/Purpose"] ==
      "Short-lived EKS demo" &&
      statement.Condition.StringEquals["aws:ResourceTag/Name"] ==
      "pricing-lab-platform-vpc"
    ])
    error_message = "Subnet and route table creation must target the managed EKS VPC."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(aws_iam_role_policy.terraform_apply.policy).Statement :
      statement.Sid == "CreateTaggedEKSNetworkChildren" &&
      contains(statement.Action, "ec2:CreateSubnet") &&
      contains(statement.Action, "ec2:CreateRouteTable") &&
      contains(
        statement.Resource,
        "arn:aws:ec2:eu-north-1:123456789012:subnet/*"
      ) &&
      contains(
        statement.Resource,
        "arn:aws:ec2:eu-north-1:123456789012:route-table/*"
      ) &&
      statement.Condition.StringEquals["aws:RequestTag/ManagedBy"] == "Terraform" &&
      statement.Condition.StringEquals["aws:RequestTag/Purpose"] ==
      "Short-lived EKS demo"
    ])
    error_message = "New subnets and route tables must be created with lab tags."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(aws_iam_role_policy.terraform_apply.policy).Statement :
      statement.Sid == "TagEKSNetworkResources" &&
      statement.Condition.StringEquals["aws:RequestTag/ManagedBy"] == "Terraform" &&
      statement.Condition.StringEquals["aws:RequestTag/Purpose"] ==
      "Short-lived EKS demo"
    ])
    error_message = "New EKS network resources must include both ownership tags."
  }
}

run "apply_role_can_read_eks_nodegroup_service_linked_role" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    expected_account_id        = "123456789012"
    github_repository_id       = "1234567890"
    github_repository_owner_id = "12345678"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(aws_iam_role_policy.terraform_apply.policy).Statement :
      statement.Sid == "ReadEKSNodegroupServiceLinkedRole" &&
      contains(statement.Action, "iam:GetRole") &&
      statement.Resource == join("", [
        "arn:aws:iam::123456789012:role/aws-service-role/",
        "eks-nodegroup.amazonaws.com/AWSServiceRoleForAmazonEKSNodegroup"
      ])
    ])
    error_message = "The apply role must read only the EKS nodegroup service-linked role."
  }
}

run "eks_storage_permissions_are_scoped" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    expected_account_id        = "123456789012"
    github_repository_id       = "1234567890"
    github_repository_owner_id = "12345678"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
  }

  assert {
    condition = alltrue([
      for statement in jsondecode(aws_iam_role_policy.terraform_plan.policy).Statement :
      !contains(statement.Action, "eks:DescribeAddon") ||
      statement.Resource == "*"
    ])
    error_message = "The plan role must be able to inspect EKS add-ons."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_eks_addons.policy
      ).Statement :
      statement.Sid == "ManageEKSAddons" &&
      contains(statement.Action, "eks:CreateAddon") &&
      contains(statement.Action, "eks:DeleteAddon") &&
      contains(statement.Action, "eks:DescribeAddon") &&
      contains(statement.Action, "eks:UpdateAddon") &&
      contains(
        statement.Resource,
        "arn:aws:eks:eu-north-1:123456789012:addon/pricing-lab-platform/aws-ebs-csi-driver/*"
      )
    ])
    error_message = "EKS add-on access must be limited to the demo cluster add-ons."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_eks_addons.policy
      ).Statement :
      statement.Sid == "ManageEKSAddonPodIdentity" &&
      contains(statement.Action, "eks:CreatePodIdentityAssociation") &&
      contains(statement.Action, "eks:DeletePodIdentityAssociation") &&
      contains(
        statement.Resource,
        "arn:aws:eks:eu-north-1:123456789012:podidentityassociation/pricing-lab-platform/*"
      )
    ])
    error_message = "Pod Identity associations must be scoped to the demo cluster."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_eks_addons.policy
      ).Statement :
      statement.Sid == "CreateTaggedEKSAddonRole" &&
      contains(statement.Action, "iam:CreateRole") &&
      statement.Resource ==
      "arn:aws:iam::123456789012:role/pricing-lab-platform-ebs-csi" &&
      statement.Condition.StringEquals["aws:RequestTag/ManagedBy"] == "Terraform"
    ])
    error_message = "Only the tagged EBS CSI IAM role may be created by the addon policy."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_eks_addons.policy
      ).Statement :
      statement.Sid == "AttachEBSCSIPolicy" &&
      contains(statement.Action, "iam:AttachRolePolicy") &&
      statement.Resource ==
      "arn:aws:iam::123456789012:role/pricing-lab-platform-ebs-csi" &&
      statement.Condition.ArnEquals["iam:PolicyARN"] ==
      "arn:aws:iam::aws:policy/service-role/AmazonEBSCSIDriverPolicy"
    ])
    error_message = "Only the EBS CSI managed policy may be attached to its role."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_eks_addons.policy
      ).Statement :
      statement.Sid == "PassEBSCSIRoleToPods" &&
      contains(statement.Action, "iam:PassRole") &&
      statement.Resource ==
      "arn:aws:iam::123456789012:role/pricing-lab-platform-ebs-csi" &&
      statement.Condition.StringEquals["iam:PassedToService"] ==
      "pods.eks.amazonaws.com"
    ])
    error_message = "Only the EBS CSI role may be passed to EKS Pod Identity."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_workflow_sqs.policy
      ).Statement :
      statement.Sid == "ManageWorkflowSqsQueues" &&
      contains(statement.Action, "sqs:CreateQueue") &&
      contains(statement.Action, "sqs:SetQueueAttributes") &&
      statement.Resource == [
        "arn:aws:sqs:eu-north-1:123456789012:pricing-lab-workflows-dev",
        "arn:aws:sqs:eu-north-1:123456789012:pricing-lab-workflows-dev-dead-letter",
        "arn:aws:sqs:eu-north-1:123456789012:pricing-lab-workflows-stage",
        "arn:aws:sqs:eu-north-1:123456789012:pricing-lab-workflows-stage-dead-letter"
      ]
    ])
    error_message = "The apply role must manage only the named workflow queues."
  }

  assert {
    condition = alltrue([
      for environment in ["dev", "stage"] :
      strcontains(
        aws_iam_role.workflow_sqs[environment].assume_role_policy,
        local.workflow_namespace_by_environment[environment]
      ) &&
      strcontains(
        aws_iam_role.workflow_sqs[environment].assume_role_policy,
        "pricing-shadow-lab"
      ) &&
      toset(jsondecode(aws_iam_policy.workflow_sqs[environment].policy).Statement[0].Action)
      == toset([
        "sqs:ChangeMessageVisibility",
        "sqs:DeleteMessage",
        "sqs:GetQueueAttributes",
        "sqs:ReceiveMessage",
        "sqs:SendMessage"
      ]) &&
      jsondecode(aws_iam_policy.workflow_sqs[environment].policy).Statement[0].Resource
      == local.workflow_sqs_queue_arns_by_environment[environment]
    ])
    error_message = "Bootstrap-owned trust and queue policies must remain environment-scoped."
  }

  assert {
    condition = alltrue(flatten([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_workflow_sqs.policy
        ).Statement : [
        for action in statement.Action :
        !contains([
          "iam:CreateRole",
          "iam:CreatePolicy",
          "iam:CreatePolicyVersion",
          "iam:PutRolePolicy",
          "iam:DeleteRolePolicy",
          "iam:UpdateAssumeRolePolicy",
          "iam:SetDefaultPolicyVersion"
        ], action)
      ]
    ]))
    error_message = "The GitHub apply role must not rewrite app role trust or permissions."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_workflow_sqs.policy
      ).Statement :
      statement.Sid == "AttachApprovedWorkflowSqsPolicies" &&
      contains(statement.Action, "iam:AttachRolePolicy") &&
      contains(statement.Action, "iam:DetachRolePolicy") &&
      statement.Condition.ArnEquals["iam:PolicyARN"] == local.workflow_sqs_policy_arns
    ])
    error_message = "The apply role may attach only the bootstrap-approved managed policies."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_workflow_sqs.policy
      ).Statement :
      statement.Sid == "ManageWorkflowSqsPodIdentity" &&
      contains(statement.Action, "eks:CreatePodIdentityAssociation") &&
      contains(statement.Action, "eks:DeletePodIdentityAssociation") &&
      contains(statement.Action, "eks:TagResource") &&
      contains(statement.Action, "eks:UntagResource") &&
      statement.Resource == [
        "arn:aws:eks:eu-north-1:123456789012:cluster/pricing-lab-platform",
        "arn:aws:eks:eu-north-1:123456789012:podidentityassociation/pricing-lab-platform/*"
      ]
    ])
    error_message = "Workflow Pod Identity management must be scoped to the EKS cluster."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_workflow_sqs.policy
      ).Statement :
      statement.Sid == "PassWorkflowSqsRoleToPods" &&
      contains(statement.Action, "iam:PassRole") &&
      statement.Resource == [
        "arn:aws:iam::123456789012:role/pricing-lab-platform-workflow-sqs-dev",
        "arn:aws:iam::123456789012:role/pricing-lab-platform-workflow-sqs-stage"
      ] &&
      statement.Condition.StringEquals["iam:PassedToService"] == "pods.eks.amazonaws.com"
    ])
    error_message = "Only the workflow SQS role may be passed to EKS Pod Identity."
  }

  assert {
    condition = alltrue([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_workflow_sqs.policy
      ).Statement :
      alltrue([
        for action in statement.Action :
        !contains([
          "iam:CreateRole",
          "iam:CreatePolicy",
          "iam:CreatePolicyVersion",
          "iam:PutRolePolicy",
          "iam:DeleteRolePolicy",
          "iam:UpdateAssumeRolePolicy",
          "iam:SetDefaultPolicyVersion"
        ], action)
      ])
    ])
    error_message = "The Terraform apply policy must not rewrite app role trust or permissions."
  }

  assert {
    condition = alltrue([
      for environment in ["dev", "stage"] :
      strcontains(
        aws_iam_role.workflow_sqs[environment].assume_role_policy,
        local.workflow_namespace_by_environment[environment]
      ) &&
      strcontains(
        aws_iam_role.workflow_sqs[environment].assume_role_policy,
        "pricing-shadow-lab"
      ) &&
      toset(
        jsondecode(aws_iam_policy.workflow_sqs[environment].policy).Statement[0].Action
        ) == toset([
          "sqs:ChangeMessageVisibility",
          "sqs:DeleteMessage",
          "sqs:GetQueueAttributes",
          "sqs:ReceiveMessage",
          "sqs:SendMessage"
      ]) &&
      jsondecode(aws_iam_policy.workflow_sqs[environment].policy)
      .Statement[0].Resource == local.workflow_sqs_queue_arns_by_environment[environment]
    ])
    error_message = "Bootstrap-managed policies and trust must remain environment-scoped."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(
        aws_iam_policy.terraform_apply_workflow_sqs.policy
      ).Statement :
      statement.Sid == "AttachApprovedWorkflowSqsPolicies" &&
      contains(statement.Action, "iam:AttachRolePolicy") &&
      contains(statement.Action, "iam:DetachRolePolicy") &&
      statement.Condition.ArnEquals["iam:PolicyARN"] == local.workflow_sqs_policy_arns
    ])
    error_message = "Terraform apply may attach only the bootstrap-approved SQS policies."
  }

  assert {
    condition = anytrue([
      for statement in jsondecode(aws_iam_role_policy.terraform_plan.policy).Statement :
      statement.Sid == "ReadEksRolesAndKey" &&
      contains(
        statement.Resource,
        "arn:aws:iam::aws:policy/service-role/AmazonEBSCSIDriverPolicy"
      ) &&
      contains(
        statement.Resource,
        "arn:aws:iam::123456789012:role/pricing-lab-platform-ebs-csi"
      )
    ])
    error_message = "The plan role must inspect the EBS CSI role and managed policy."
  }
}

run "bootstrap_rejects_an_unexpected_aws_account" {
  command = plan

  variables {
    aws_region                 = "eu-north-1"
    expected_account_id        = "999999999999"
    github_repository_id       = "1234567890"
    github_repository_owner_id = "12345678"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
  }

  expect_failures = [
    data.aws_caller_identity.current
  ]
}
