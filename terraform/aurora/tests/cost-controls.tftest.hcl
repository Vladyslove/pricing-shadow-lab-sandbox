mock_provider "aws" {}

run "aurora_is_private_encrypted_and_cost_bounded" {
  command = plan

  variables {
    aws_region          = "eu-central-1"
    vpc_id              = "vpc-0123456789abcdef0"
    private_subnet_ids  = ["subnet-0123456789abcdef0", "subnet-1123456789abcdef0"]
    allowed_cidr_blocks = []
  }

  assert {
    condition     = aws_rds_cluster.pricing.storage_encrypted
    error_message = "The Aurora cluster must encrypt storage."
  }

  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.pricing) == 0
    error_message = "The default plan must not expose PostgreSQL ingress."
  }

  assert {
    condition     = aws_rds_cluster.pricing.serverlessv2_scaling_configuration[0].max_capacity <= 1
    error_message = "The serverless cluster must be capped at one ACU by default."
  }

  assert {
    condition     = aws_rds_cluster_instance.writer.publicly_accessible == false
    error_message = "The Aurora writer must stay private."
  }
}
