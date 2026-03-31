# 1_core_infra/rds.tf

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
  identifier             = "ournight-db"
  engine                 = "postgres"
  engine_version         = "15"
  instance_class         = "db.t3.micro"
  allocated_storage      = 20
  db_name                = "ournight"
  username               = "yyoungjin"
  password               = var.db_password
  db_subnet_group_name   = aws_db_subnet_group.db_subnet.name
  vpc_security_group_ids = [aws_security_group.rds_sg.id]
  skip_final_snapshot    = true
  
  # 핵심: 실수로 부수는 것 방지!
  lifecycle {
    prevent_destroy = true
  }
}