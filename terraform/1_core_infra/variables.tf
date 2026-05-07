variable "aws_dev_account_id" {
  description = "Alpha/dev 인프라를 관리하는 AWS account ID. 다른 계정 credential로 apply하면 provider가 실패한다."
  type        = string
  default     = "000000000001"
}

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

variable "rds_restore_snapshot_identifier" {
  description = "복구 모드: 이 스냅샷 ID로 DB 생성. null이면 신규. 최근 수동 스냅샷 자동 선택과 함께 쓰지 말 것."
  type        = string
  nullable    = true
  default     = null
}

variable "rds_restore_from_latest_manual_snapshot" {
  description = "true이면 수동 스냅샷 중 최신으로 복구(rds_restore_snapshot_identifier가 null일 때만 data 소스 조회)."
  type        = bool
  default     = false
}

variable "rds_restore_latest_snapshot_source_db_identifier" {
  description = "최근 수동 스냅샷 조회 시 원본 DBInstanceIdentifier (보통 ournight-db)."
  type        = string
  default     = "ournight-db"
}
