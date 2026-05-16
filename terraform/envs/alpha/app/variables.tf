variable "account_id" {
  type        = string
  default     = "000000000001"
  description = "Alpha(개발) 계정"
}

variable "ecr_image_tag" {
  type    = string
  default = "alpha"
}
