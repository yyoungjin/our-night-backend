terraform {
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }

  # 계정 000000000002에 버킷 생성 후 init
  # aws s3 mb s3://ournight-terraform-state-prod --region ap-northeast-2
  backend "s3" {
    bucket  = "ournight-terraform-state-prod"
    key     = "prod/core/terraform.tfstate"
    region  = "ap-northeast-2"
    encrypt = true
  }
}
