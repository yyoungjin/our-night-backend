variable "name_prefix" { type = string }

# true면 예전 2_app_infra (계정 000000000001)에서 쓰던 AWS 리소스 이름과 동일 (import·기존 인프라 인계용)
variable "use_legacy_ournight_names" {
  type    = bool
  default = false
}

variable "vpc_id" { type = string }
variable "public_subnet_ids" { type = list(string) }
variable "private_subnet_ids" { type = list(string) }
variable "route53_zone_id" { type = string }

variable "ecr_image" {
  type        = string
  description = "배포할 ECR 이미지 전체 URI"
}
variable "api_domain" {
  type        = string
  description = "API 도메인 (예: api.alpha.ournight.co.kr)"
}

# Spring 앱 환경변수
variable "spring_profile" { type = string }
variable "app_client_base_url" { type = string }
variable "cors_allowed_origins" {
  type        = string
  default     = null
  nullable    = true
  description = "Comma-separated CORS origins. Defaults to app_client_base_url."
}
variable "aws_s3_bucket" { type = string }
variable "aws_s3_domain" { type = string }
variable "ssm_parameter_prefix" {
  type        = string
  description = "SSM prefix (예: /ournight/alpha)"
}

# 컨테이너 스펙 — alpha와 prod 동일하게 유지
variable "container_cpu" {
  type    = number
  default = 512
}
variable "container_memory" {
  type    = number
  default = 1024
}

# ECS 스케일링
variable "ecs_desired_count" {
  type    = number
  default = 1
}
variable "ecs_min_capacity" {
  type    = number
  default = 1
}
variable "ecs_max_capacity" {
  type    = number
  default = 4
}

variable "enable_response_time_scale_out" {
  type        = bool
  default     = false
  description = "Enable ECS scale-out when ALB target response time is high."
}

variable "response_time_scale_out_threshold_seconds" {
  type        = number
  default     = 1
  description = "Scale out when ALB TargetResponseTime average is above this many seconds."
}

variable "response_time_scale_out_period_seconds" {
  type        = number
  default     = 60
  description = "CloudWatch alarm period for ALB TargetResponseTime."
}

variable "response_time_scale_out_evaluation_periods" {
  type        = number
  default     = 2
  description = "Number of consecutive periods above threshold before scale-out."
}

variable "response_time_scale_out_cooldown_seconds" {
  type        = number
  default     = 180
  description = "Cooldown after response-time based scale-out."
}

variable "enable_response_time_warning_alarm" {
  type        = bool
  default     = false
  description = "Enable warning notification when ALB target response time is elevated."
}

variable "response_time_warning_threshold_seconds" {
  type        = number
  default     = 0.6
  description = "Notify when ALB TargetResponseTime average is above this many seconds."
}

variable "response_time_warning_period_seconds" {
  type        = number
  default     = 60
  description = "CloudWatch alarm period for response time warning."
}

variable "response_time_warning_evaluation_periods" {
  type        = number
  default     = 1
  description = "Number of consecutive periods above threshold before warning."
}

# CloudWatch
variable "log_retention_days" {
  type    = number
  default = 14
}
