# 테스트 이미지 CDN — ournight-s3-test + local.ournight.co.kr
# (SPA용 403/404 → index.html 매핑 없음 — 이미지 URL이 HTML로 바뀌는 문제 방지)

data "aws_route53_zone" "main" {
  name = "ournight.co.kr"
}

resource "aws_cloudfront_origin_access_control" "test_images" {
  name                              = "ournight-s3-test-oac"
  description                       = "CloudFront OAC for ournight-s3-test"
  origin_access_control_origin_type = "s3"
  signing_behavior                  = "always"
  signing_protocol                  = "sigv4"
}

resource "aws_acm_certificate" "local_ournight" {
  provider          = aws.us_east_1
  domain_name       = "local.ournight.co.kr"
  validation_method = "DNS"
  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_route53_record" "local_ournight_cert_validation" {
  for_each = {
    for dvo in aws_acm_certificate.local_ournight.domain_validation_options : dvo.domain_name => {
      name   = dvo.resource_record_name
      record = dvo.resource_record_value
      type   = dvo.resource_record_type
    }
  }
  allow_overwrite = true
  name            = each.value.name
  records         = [each.value.record]
  ttl             = 60
  type            = each.value.type
  zone_id         = data.aws_route53_zone.main.zone_id
}

resource "aws_acm_certificate_validation" "local_ournight" {
  provider                = aws.us_east_1
  certificate_arn         = aws_acm_certificate.local_ournight.arn
  validation_record_fqdns = [for r in aws_route53_record.local_ournight_cert_validation : r.fqdn]
}

locals {
  test_origin_id = "s3-ournight-s3-test"
}

resource "aws_cloudfront_distribution" "test_images" {
  aliases         = ["local.ournight.co.kr"]
  comment         = "ournight test images (ournight-s3-test)"
  enabled         = true
  is_ipv6_enabled = true
  price_class     = "PriceClass_100"

  origin {
    domain_name              = aws_s3_bucket.image_bucket_test.bucket_regional_domain_name
    origin_id                = local.test_origin_id
    origin_access_control_id = aws_cloudfront_origin_access_control.test_images.id
  }

  default_cache_behavior {
    allowed_methods        = ["GET", "HEAD"]
    cached_methods         = ["GET", "HEAD"]
    target_origin_id       = local.test_origin_id
    viewer_protocol_policy = "redirect-to-https"
    compress               = true
    # AWS managed: CachingOptimized / CORS-S3Origin (prod CF 와 동일 패턴)
    cache_policy_id            = "658327ea-f89d-4fab-a63d-7e88639e58f6"
    origin_request_policy_id   = "88a5eaf4-2fd4-4709-b370-b4c650ea3fcf"
    response_headers_policy_id = "5cc3b908-e619-4b99-88e5-2cf7f45965bd"
  }

  restrictions {
    geo_restriction {
      restriction_type = "none"
    }
  }

  viewer_certificate {
    acm_certificate_arn            = aws_acm_certificate_validation.local_ournight.certificate_arn
    cloudfront_default_certificate = false
    ssl_support_method             = "sni-only"
    minimum_protocol_version       = "TLSv1.2_2021"
  }
}

resource "aws_route53_record" "local_ournight_images" {
  zone_id = data.aws_route53_zone.main.zone_id
  name    = "local.ournight.co.kr"
  type    = "A"

  alias {
    name                   = aws_cloudfront_distribution.test_images.domain_name
    zone_id                = aws_cloudfront_distribution.test_images.hosted_zone_id
    evaluate_target_health = false
  }
}

# OAC: 이 배포에서만 테스트 버킷 객체 읽기 허용
resource "aws_s3_bucket_policy" "image_bucket_test_cloudfront" {
  bucket = aws_s3_bucket.image_bucket_test.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid    = "AllowCloudFrontServicePrincipalReadOnly"
        Effect = "Allow"
        Principal = {
          Service = "cloudfront.amazonaws.com"
        }
        Action   = "s3:GetObject"
        Resource = "${aws_s3_bucket.image_bucket_test.arn}/*"
        Condition = {
          StringEquals = {
            "AWS:SourceArn" = aws_cloudfront_distribution.test_images.arn
          }
        }
      }
    ]
  })

  depends_on = [aws_cloudfront_distribution.test_images]
}
