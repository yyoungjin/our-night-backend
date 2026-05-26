variable "account_id" {
  type    = string
  default = "000000000002"
}

variable "ecr_image_tag" {
  type    = string
  default = "latest"

  validation {
    condition     = length(trimspace(var.ecr_image_tag)) > 0
    error_message = "ecr_image_tag must not be empty. Set IMAGE_TAG or pass -var=\"ecr_image_tag=<tag>\"."
  }
}
