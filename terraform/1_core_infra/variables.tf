variable "db_password" {
  description = "RDS master password. 예: export TF_VAR_db_password='...'"
  type        = string
  sensitive   = true

  validation {
    condition     = length(var.db_password) >= 8 && length(var.db_password) <= 128
    error_message = "RDS 비밀번호는 8~128자여야 합니다."
  }
}

variable "db_final_snapshot_identifier" {
  description = "RDS 인스턴스 삭제 시 생성할 최종 스냅샷 이름(리전·계정 내 유일). 재삭제 시 이름 충돌 나면 다른 값으로 바꿔서 destroy."
  type        = string
  default     = "ournight-db-final-snapshot"

  validation {
    condition     = length(var.db_final_snapshot_identifier) >= 1 && length(var.db_final_snapshot_identifier) <= 255
    error_message = "final_snapshot_identifier 는 1~255자여야 합니다."
  }
}
