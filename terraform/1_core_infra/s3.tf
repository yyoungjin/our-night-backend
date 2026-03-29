# 1_core_infra/s3.tf

resource "aws_s3_bucket" "image_bucket" {
  bucket = "ournight-s3-alpha"
  
  # 아래 태그 블록을 코드에 추가하세요.
  tags = {
    Project = "OurNight"
  }
}