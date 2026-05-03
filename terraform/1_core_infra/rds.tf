# 1_core_infra/rds.tf
#
# 복구 예시 (최근 수동 스냅샷):
#   TF_VAR_rds_restore_from_latest_manual_snapshot=true terraform apply
# 복구 예시 (특정 스냅샷):
#   TF_VAR_rds_restore_snapshot_identifier=ournight-db-final-snapshot terraform apply

data "aws_db_snapshot" "latest_manual" {
  count = var.rds_restore_from_latest_manual_snapshot && var.rds_restore_snapshot_identifier == null ? 1 : 0

  db_instance_identifier = var.rds_restore_latest_snapshot_source_db_identifier
  snapshot_type          = "manual"
  most_recent            = true
}

locals {
  rds_latest_manual_snapshot_id = length(data.aws_db_snapshot.latest_manual) > 0 ? data.aws_db_snapshot.latest_manual[0].db_snapshot_identifier : null
  # coalesce(null, null) 는 Terraform에서 에러 → 명시 분기
  rds_snapshot_id_for_restore = (
    var.rds_restore_snapshot_identifier != null && var.rds_restore_snapshot_identifier != ""
    ? var.rds_restore_snapshot_identifier
    : local.rds_latest_manual_snapshot_id
  )
  rds_create_from_snapshot = local.rds_snapshot_id_for_restore != null && local.rds_snapshot_id_for_restore != ""
}

# RDS용 보안 그룹 (내부에서만 접근 가능하게)
resource "aws_security_group" "rds_sg" {
  name        = "ournight-rds-sg"
  description = "Allow DB connection from VPC"
  vpc_id      = aws_vpc.main.id

  ingress {
    from_port   = 5432
    to_port     = 5432
    protocol    = "tcp"
    cidr_blocks = [aws_vpc.main.cidr_block] # VPC 내부(EC2)에서만 접근 허용!
  }
}

# 프라이빗 서브넷 그룹 묶기
resource "aws_db_subnet_group" "db_subnet" {
  name       = "ournight-db-subnet"
  subnet_ids = [aws_subnet.private_a.id, aws_subnet.private_c.id]
}

# PostgreSQL 인스턴스
resource "aws_db_instance" "postgres" {
  identifier = "ournight-db"

  snapshot_identifier = local.rds_create_from_snapshot ? local.rds_snapshot_id_for_restore : null

  # 스냅샷 복구 시 엔진/용량/DB명 등은 스냅샷에서 가져오므로 생략(null). 신규 생성 시에만 지정.
  engine               = local.rds_create_from_snapshot ? null : "postgres"
  engine_version       = local.rds_create_from_snapshot ? null : "15"
  allocated_storage    = local.rds_create_from_snapshot ? null : 20
  db_name              = local.rds_create_from_snapshot ? null : "ournight"
  username             = local.rds_create_from_snapshot ? null : "yyoungjin"
  password             = var.db_password

  instance_class        = "db.t3.micro"
  db_subnet_group_name  = aws_db_subnet_group.db_subnet.name
  vpc_security_group_ids = [aws_security_group.rds_sg.id]

  skip_final_snapshot       = false
  final_snapshot_identifier = var.db_final_snapshot_identifier

  # 핵심: 실수로 부수는 것 방지!
  lifecycle {
    prevent_destroy = true
  }
}