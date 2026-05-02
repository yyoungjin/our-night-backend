# 1_core_infra/outputs.tf

# 1. 만들어진 VPC의 고유 ID (나중에 EC2 만들 때 필요함)
output "vpc_id" {
  description = "우리만의 네트워크 땅(VPC) ID"
  value       = aws_vpc.main.id
}

# 2. 퍼블릭 서브넷 ID (ALB와 EC2가 들어갈 방)
output "public_subnet_a_id" {
  description = "퍼블릭 서브넷 A의 ID"
  value       = aws_subnet.public_a.id
}

output "public_subnet_c_id" {
  description = "퍼블릭 서브넷 C의 ID"
  value       = aws_subnet.public_c.id
}

# 3. 데이터베이스 접속 주소 (Spring Boot 환경변수에 넣을 주소!)
output "rds_endpoint" {
  description = "PostgreSQL 데이터베이스 엔드포인트"
  value       = aws_db_instance.postgres.endpoint
}

output "private_subnet_a_id" { value = aws_subnet.private_a.id }
output "private_subnet_c_id" { value = aws_subnet.private_c.id }

output "local_image_cdn_host" {
  description = "로컬 이미지용 S3 호스트 — AWS_S3_DOMAIN 기본값과 동일(직접 S3, CloudFront 없음)"
  value       = aws_s3_bucket.image_bucket_local_runtime.bucket_regional_domain_name
}
