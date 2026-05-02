# 1_core_infra/s3.tf
#
# 이미 콘솔에서 만든 버킷을 state에 넣기:
#   cd terraform/1_core_infra && terraform init
#   terraform import 'aws_s3_bucket.image_bucket' ournight-s3-alpha
#   terraform import 'aws_s3_bucket.image_bucket_test' ournight-s3-test

resource "aws_s3_bucket" "image_bucket" {
  bucket        = "ournight-s3-alpha"
  force_destroy = true

  tags = {
    Project = "OurNight"
  }
}

resource "aws_s3_bucket" "image_bucket_test" {
  bucket        = "ournight-s3-test"
  force_destroy = true

  tags = {
    Project = "OurNight"
    Env     = "dev"
  }
}

resource "aws_s3_bucket" "image_bucket_alpha_runtime" {
  bucket        = "ournight-s3-alpha-runtime"
  force_destroy = true

  tags = {
    Project = "OurNight"
    Env     = "alpha-runtime"
  }
}