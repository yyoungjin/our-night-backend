# 1_core_infra/main.tf

provider "aws" {
  region              = "ap-northeast-2"
  allowed_account_ids = [var.aws_dev_account_id]
}

# CloudFront 커스텀 도메인용 ACM은 us-east-1 에만 생성 가능
provider "aws" {
  alias               = "us_east_1"
  region              = "us-east-1"
  allowed_account_ids = [var.aws_dev_account_id]
}

# ---------------------------------------------------
# 1. VPC
# ---------------------------------------------------
resource "aws_vpc" "main" {
  cidr_block           = "10.0.0.0/16"
  enable_dns_hostnames = true
  enable_dns_support   = true

  tags = { Name = "ournight-vpc" }
}

# 인터넷 게이트웨이 (외부와 통신하는 대문)
resource "aws_internet_gateway" "igw" {
  vpc_id = aws_vpc.main.id
  tags   = { Name = "ournight-igw" }
}

# ---------------------------------------------------
# 2. Subnets (퍼블릭 2개, 프라이빗 2개)
# ---------------------------------------------------
# 퍼블릭 A, C (ALB, EC2용)
resource "aws_subnet" "public_a" {
  vpc_id                  = aws_vpc.main.id
  cidr_block              = "10.0.1.0/24"
  availability_zone       = "ap-northeast-2a"
  map_public_ip_on_launch = true # EC2 생성 시 퍼블릭 IP 자동 할당
  tags                    = { Name = "ournight-public-a" }
}

resource "aws_subnet" "public_c" {
  vpc_id                  = aws_vpc.main.id
  cidr_block              = "10.0.2.0/24"
  availability_zone       = "ap-northeast-2c"
  map_public_ip_on_launch = true
  tags                    = { Name = "ournight-public-c" }
}

# 프라이빗 A, C (RDS용)
resource "aws_subnet" "private_a" {
  vpc_id            = aws_vpc.main.id
  cidr_block        = "10.0.11.0/24"
  availability_zone = "ap-northeast-2a"
  tags              = { Name = "ournight-private-a" }
}

resource "aws_subnet" "private_c" {
  vpc_id            = aws_vpc.main.id
  cidr_block        = "10.0.12.0/24"
  availability_zone = "ap-northeast-2c"
  tags              = { Name = "ournight-private-c" }
}

# 퍼블릭 라우팅 테이블 (대문으로 나가는 길 안내)
resource "aws_route_table" "public_rt" {
  vpc_id = aws_vpc.main.id
  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.igw.id
  }
}

resource "aws_route_table_association" "public_a_assoc" {
  subnet_id      = aws_subnet.public_a.id
  route_table_id = aws_route_table.public_rt.id
}

resource "aws_route_table_association" "public_c_assoc" {
  subnet_id      = aws_subnet.public_c.id
  route_table_id = aws_route_table.public_rt.id
}
