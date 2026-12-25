mock_provider "aws" {}

run "ecr_is_immutable_scanned_and_storage_bounded" {
  command = plan

  variables {
    aws_region                 = "eu-central-1"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
    github_oidc_provider_arn   = ""
    enable_github_actions_role = false
    enable_eks                 = false
    private_subnet_ids         = []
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
    private_subnet_ids         = []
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

run "enabled_eks_uses_only_private_subnets_and_endpoints" {
  command = plan

  variables {
    aws_region                 = "eu-central-1"
    name_prefix                = "pricing-lab"
    github_repository          = "Vladyslove/pricing-shadow-lab-sandbox"
    github_oidc_provider_arn   = ""
    enable_github_actions_role = false
    enable_eks                 = true
    private_subnet_ids = [
      "subnet-0123456789abcdef0",
      "subnet-1123456789abcdef0"
    ]
  }

  assert {
    condition     = aws_eks_cluster.platform[0].vpc_config[0].endpoint_public_access == false
    error_message = "The EKS API must not be public."
  }

  assert {
    condition = contains(
      aws_eks_cluster.platform[0].vpc_config[0].subnet_ids,
      "subnet-0123456789abcdef0"
    )
    error_message = "EKS must use the first caller-provided private subnet."
  }

  assert {
    condition = contains(
      aws_eks_cluster.platform[0].vpc_config[0].subnet_ids,
      "subnet-1123456789abcdef0"
    )
    error_message = "EKS must use the second caller-provided private subnet."
  }
}
