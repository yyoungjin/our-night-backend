variable "account_id" {
  type    = string
  default = "000000000002"
}

variable "db_password" {
  type      = string
  sensitive = true
}

variable "db_username" {
  type        = string
  default     = "ournight"
  description = "RDS 마스터 사용자명"
}

variable "rds_restore_snapshot_identifier" {
  type     = string
  nullable = true
  default  = null
}

variable "alpha_name_servers" {
  type        = list(string)
  default     = []
  description = "dev 계정 alpha.ournight.co.kr hosted zone NS. 비어 있으면 위임 레코드를 만들지 않음"
}
