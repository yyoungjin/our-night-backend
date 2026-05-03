resource "aws_ecr_repository" "api_server" {
  name         = "ournight-api-server"
  force_delete = true
}