variable "account_id" {
  type        = string
  default     = "000000000001"
  description = "Alpha(개발) 계정"
}

variable "api_domain" {
  type    = string
  default = "api.ournight.co.kr"
  description = "Alpha API 호스트네임 (기존 import 인프라는 api.ournight.co.kr). api.alpha 로 바꿀 때는 새 ACM+Route53 적용 후 imports.tf 갱신"
}

variable "ecr_image_tag" {
  type        = string
  default     = "alpha"
  description = "import 직후 태스크 정의 교체 없으려면 실행 중과 동일한 태그(예: 커밋 sha) 사용"
}

variable "app_client_base_url" {
  type        = string
  default     = "https://ournight.co.kr"
  description = "프론트 URL. import 직후 drift 줄이려면 실행 중 값과 동일하게. alpha 는 https://alpha.ournight.co.kr"
}
