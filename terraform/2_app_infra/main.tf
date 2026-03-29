# 2_app_infra/main.tf

provider "aws" {
  region = "ap-northeast-2"
}

# ⭐️ 1_core_infra에서 만든 땅(VPC)과 방(Subnet) 정보 가져오기
data "terraform_remote_state" "core" {
  backend = "local"
  config = {
    path = "../1_core_infra/terraform.tfstate"
  }
}

locals {
  vpc_id    = data.terraform_remote_state.core.outputs.vpc_id
  public_a  = data.terraform_remote_state.core.outputs.public_subnet_a_id
  public_c  = data.terraform_remote_state.core.outputs.public_subnet_c_id
  private_a = data.terraform_remote_state.core.outputs.private_subnet_a_id
  private_c = data.terraform_remote_state.core.outputs.private_subnet_c_id
}

# ---------------------------------------------------
# 1. 보안 그룹 (Security Groups)
# ---------------------------------------------------
# ALB: 전 세계 누구나 80, 443 포트로 접근 가능
resource "aws_security_group" "alb_sg" {
  name   = "ournight-alb-sg"
  vpc_id = local.vpc_id

  ingress {
    from_port   = 80
    to_port     = 80
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }
  ingress {
    from_port   = 443
    to_port     = 443
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }
  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

# EC2: 오직 ALB를 통해서만 8080 포트 접근 가능 (보안 핵심!)
resource "aws_security_group" "ec2_sg" {
  name   = "ournight-ec2-sg"
  vpc_id = local.vpc_id

  ingress {
    from_port       = 8080
    to_port         = 8080
    protocol        = "tcp"
    security_groups = [aws_security_group.alb_sg.id]
  }
  ingress {
    from_port   = 22
    to_port     = 22
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"] # 테스트용 SSH 전체 개방
  }
  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

# Redis: 오직 EC2에서만 6379 포트 접근 가능
resource "aws_security_group" "redis_sg" {
  name   = "ournight-redis-sg"
  vpc_id = local.vpc_id

  ingress {
    from_port       = 6379
    to_port         = 6379
    protocol        = "tcp"
    security_groups = [aws_security_group.ec2_sg.id]
  }
  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

# ---------------------------------------------------
# 2. EC2 (Spring Boot 서버) & ALB 
# ---------------------------------------------------
data "aws_ami" "amazon_linux" {
  most_recent = true
  owners      = ["amazon"]
  filter {
    name   = "name"
    values = ["al2023-ami-2023.*-x86_64"]
  }
}

resource "aws_instance" "api_server" {
  ami                    = data.aws_ami.amazon_linux.id
  instance_type          = "t3.micro"
  subnet_id              = local.public_a
  vpc_security_group_ids = [aws_security_group.ec2_sg.id]
  tags                   = { Name = "ournight-api-server" }
}

resource "aws_lb" "api_alb" {
  name               = "ournight-api-alb"
  internal           = false
  load_balancer_type = "application"
  security_groups    = [aws_security_group.alb_sg.id]
  subnets            = [local.public_a, local.public_c]
}

resource "aws_lb_target_group" "api_tg" {
  name     = "ournight-api-tg"
  port     = 8080
  protocol = "HTTP"
  vpc_id   = local.vpc_id
  health_check { path = "/" } # 나중에 서버 띄우면 헬스체크용 경로 맞춰주기
}

resource "aws_lb_target_group_attachment" "api_attach" {
  target_group_arn = aws_lb_target_group.api_tg.arn
  target_id        = aws_instance.api_server.id
  port             = 8080
}

# ---------------------------------------------------
# 3. Redis (ElastiCache) - 프라이빗에 배치
# ---------------------------------------------------
resource "aws_elasticache_subnet_group" "redis_subnet" {
  name       = "ournight-redis-subnet"
  subnet_ids = [local.private_a, local.private_c]
}

resource "aws_elasticache_cluster" "redis" {
  cluster_id           = "ournight-redis"
  engine               = "redis"
  node_type            = "cache.t3.micro"
  num_cache_nodes      = 1
  parameter_group_name = "default.redis7"
  subnet_group_name    = aws_elasticache_subnet_group.redis_subnet.name
  security_group_ids   = [aws_security_group.redis_sg.id]
}