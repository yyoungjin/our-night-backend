resource "aws_cloudfront_distribution" "frontend" {
  aliases = [
    "image.ournight.co.kr",
    "ournight.co.kr",
  ]
  comment             = "ournight-image-cdn"
  enabled             = true

  default_root_object = "index.html" // 루트 도메인 접속시 보여줄 파일
  custom_error_response {
    error_caching_min_ttl = 0
    error_code            = 403
    response_code         = 200
    response_page_path    = "/index.html"
  }
  custom_error_response {
    error_caching_min_ttl = 0
    error_code            = 404
    response_code         = 200
    response_page_path    = "/index.html"
  }
  
  http_version        = "http2"
  is_ipv6_enabled     = true
  price_class         = "PriceClass_All"
  retain_on_delete    = false
  wait_for_deployment = true
  web_acl_id          = "arn:aws:wafv2:us-east-1:000000000001:global/webacl/CreatedByCloudFront-63fe2d54/67f805fa-2859-4cd5-b432-f184fa690106"

  tags = {
    "Name" = "ournight-image-cdn"
  }

  default_cache_behavior {
    allowed_methods = [
      "GET",
      "HEAD",
    ]
    cache_policy_id            = "658327ea-f89d-4fab-a63d-7e88639e58f6"
    cached_methods = [
      "GET",
      "HEAD",
    ]
    compress                   = true
    origin_request_policy_id   = "88a5eaf4-2fd4-4709-b370-b4c650ea3fcf"
    response_headers_policy_id = "5cc3b908-e619-4b99-88e5-2cf7f45965bd"
    smooth_streaming           = false
    target_origin_id           = "ournight-s3-alpha.s3.ap-northeast-2.amazonaws.com-mmnlgygu1k9"
    viewer_protocol_policy     = "redirect-to-https"
  }

  origin {
    connection_attempts      = 3
    connection_timeout       = 10
    domain_name              = "ournight-s3-alpha.s3.ap-northeast-2.amazonaws.com"
    origin_access_control_id = "EXXXXXXXXXXXXX"
    origin_id                = "ournight-s3-alpha.s3.ap-northeast-2.amazonaws.com-mmnlgygu1k9"
  }

  restrictions {
    geo_restriction {
      restriction_type = "none"
    }
  }

  viewer_certificate {
    acm_certificate_arn            = "arn:aws:acm:us-east-1:000000000001:certificate/REDACTED"
    cloudfront_default_certificate = false
    minimum_protocol_version       = "TLSv1.2_2021"
    ssl_support_method             = "sni-only"
  }
}