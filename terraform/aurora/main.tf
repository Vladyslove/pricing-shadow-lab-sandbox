resource "aws_db_subnet_group" "pricing" {
  name       = "${var.name_prefix}-subnets"
  subnet_ids = tolist(var.private_subnet_ids)

  tags = {
    Name      = "${var.name_prefix}-subnets"
    ManagedBy = "Terraform"
    Purpose   = "Personal learning environment; no production traffic"
  }
}

resource "aws_security_group" "pricing" {
  name_prefix = "${var.name_prefix}-aurora-"
  description = "Restricted PostgreSQL access for the pricing lab."
  vpc_id      = var.vpc_id

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name      = "${var.name_prefix}-aurora"
    ManagedBy = "Terraform"
    Purpose   = "Personal learning environment; no production traffic"
  }
}

resource "aws_vpc_security_group_ingress_rule" "pricing" {
  for_each = var.allowed_cidr_blocks

  security_group_id = aws_security_group.pricing.id
  description       = "PostgreSQL from an explicitly allowed client CIDR."
  from_port         = 5432
  to_port           = 5432
  ip_protocol       = "tcp"
  cidr_ipv4         = each.value
}

resource "aws_rds_cluster" "pricing" {
  cluster_identifier          = "${var.name_prefix}-aurora"
  engine                      = "aurora-postgresql"
  engine_version              = var.engine_version
  database_name               = var.database_name
  master_username             = var.master_username
  manage_master_user_password = true
  db_subnet_group_name        = aws_db_subnet_group.pricing.name
  vpc_security_group_ids      = [aws_security_group.pricing.id]
  storage_encrypted           = true
  backup_retention_period     = 1
  deletion_protection         = false
  skip_final_snapshot         = true

  serverlessv2_scaling_configuration {
    min_capacity = 0.5
    max_capacity = 1
  }

  tags = {
    Name      = "${var.name_prefix}-aurora"
    ManagedBy = "Terraform"
    Purpose   = "Personal learning environment; no production traffic"
  }
}

resource "aws_rds_cluster_instance" "writer" {
  identifier                 = "${var.name_prefix}-writer"
  cluster_identifier         = aws_rds_cluster.pricing.id
  instance_class             = "db.serverless"
  engine                     = aws_rds_cluster.pricing.engine
  publicly_accessible        = false
  auto_minor_version_upgrade = true

  tags = {
    Name      = "${var.name_prefix}-writer"
    ManagedBy = "Terraform"
    Purpose   = "Personal learning environment; no production traffic"
  }
}
