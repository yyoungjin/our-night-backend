variable "account_id" {
  type    = string
  default = "000000000002"
}

variable "db_password" {
  type      = string
  sensitive = true
}

variable "rds_restore_snapshot_identifier" {
  type     = string
  nullable = true
  default  = null
}
