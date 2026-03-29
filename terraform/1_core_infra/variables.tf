variable "db_password" {
  description = "RDS master password. 예: export TF_VAR_db_password='...'"
  type        = string
  sensitive   = true

  validation {
    condition     = length(var.db_password) >= 8 && length(var.db_password) <= 128
    error_message = "RDS 비밀번호는 8~128자여야 합니다."
  }
}
