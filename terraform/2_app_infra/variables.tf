variable "aws_dev_account_id" {
  description = "Alpha/dev 앱 인프라를 관리하는 AWS account ID. 다른 계정 credential로 apply하면 provider가 실패한다."
  type        = string
  default     = "000000000001"
}

variable "ecr_image_tag" {
  description = "ECS에서 실행할 ECR 이미지 태그"
  type        = string
  default     = "alpha"
}

variable "spring_profile" {
  description = "Spring Boot active profile"
  type        = string
  default     = "alpha"
}

variable "app_client_base_url" {
  description = "프론트엔드 기본 URL"
  type        = string
  default     = "https://ournight.co.kr"
}

variable "aws_s3_bucket" {
  description = "API 서버가 업로드에 사용할 S3 버킷"
  type        = string
  default     = "ournight-s3-alpha-runtime"
}

variable "aws_s3_domain" {
  description = "이미지 응답에 사용할 S3/CloudFront 도메인"
  type        = string
  default     = "alpha.image.ournight.co.kr"
}

variable "ssm_parameter_prefix" {
  description = "ECS task가 읽을 SSM Parameter Store prefix"
  type        = string
  default     = "/ournight/alpha"
}

variable "container_cpu" {
  description = "Fargate task CPU"
  type        = number
  default     = 512
}

variable "container_memory" {
  description = "Fargate task memory"
  type        = number
  default     = 1024
}

variable "ecs_desired_count" {
  description = "기본 실행 task 수"
  type        = number
  default     = 1
}

variable "ecs_min_capacity" {
  description = "ECS autoscaling 최소 task 수"
  type        = number
  default     = 1
}

variable "ecs_max_capacity" {
  description = "ECS autoscaling 최대 task 수"
  type        = number
  default     = 4
}
