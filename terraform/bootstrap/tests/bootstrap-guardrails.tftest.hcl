mock_provider "aws" {
  mock_data "aws_caller_identity" {
    defaults = {
      account_id = "123456789012"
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
      length(aws_iam_role_policy.terraform_apply.policy) < 10000
    )
    error_message = "Terraform role inline policies must stay below the IAM size limit."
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
