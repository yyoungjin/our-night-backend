variable "name_prefix"     { type = string }
variable "domain_name" {
  type        = string
  description = "CloudFront alias 도메인 (예: alpha.ournight.co.kr)"
}
variable "s3_bucket_name" {
  type        = string
  description = "정적 파일을 담을 S3 버킷 이름"
}
variable "route53_zone_id" { type = string }

variable "is_spa" {
  type        = bool
  default     = false
  description = "true면 SPA 라우팅 설정 (default_root_object + 4xx → index.html)"
}

variable "price_class" {
  type    = string
  default = "PriceClass_100"
}
