# 1_core_infra/s3.tf
#
# import 예:
#   terraform import 'aws_s3_bucket.image_bucket_local_runtime' ournight-s3-local-runtime
#
# 로컬 이미지 버킷은 CloudFront 없이 S3 가상 호스트 URL로 접근(개발용 공개 읽기).

resource "aws_s3_bucket" "image_bucket" {
  bucket        = "ournight-s3-alpha"
  force_destroy = true

  tags = {
    Project = "OurNight"
  }
}

resource "aws_s3_bucket" "image_bucket_local_runtime" {
  bucket        = "ournight-s3-local-runtime"
  force_destroy = true

  tags = {
    Project = "OurNight"
    Env     = "local-runtime"
  }
}

# 개발용: 브라우저에서 이미지 URL 직접 열기 — 운영 버킷에는 적용하지 않음
resource "aws_s3_bucket_public_access_block" "image_bucket_local_runtime" {
  bucket = aws_s3_bucket.image_bucket_local_runtime.id

  block_public_acls       = true
  block_public_policy     = false
  ignore_public_acls      = true
  restrict_public_buckets = false
}

resource "aws_s3_bucket_policy" "image_bucket_local_runtime_public_read" {
  bucket = aws_s3_bucket.image_bucket_local_runtime.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid       = "LocalDevPublicReadObjects"
        Effect    = "Allow"
        Principal = "*"
        Action    = "s3:GetObject"
        Resource  = "${aws_s3_bucket.image_bucket_local_runtime.arn}/*"
      }
    ]
  })

  depends_on = [aws_s3_bucket_public_access_block.image_bucket_local_runtime]
}

resource "aws_s3_bucket" "image_bucket_alpha_runtime" {
  bucket        = "ournight-s3-alpha-runtime"
  force_destroy = true

  tags = {
    Project = "OurNight"
    Env     = "alpha-runtime"
  }
}
