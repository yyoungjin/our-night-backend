output "redis_primary_address" {
  description = "ElastiCache Redis 기본 노드 주소"
  value       = aws_elasticache_cluster.redis.cache_nodes[0].address
}

output "redis_port" {
  description = "Redis 포트(기본 6379)"
  value       = aws_elasticache_cluster.redis.port
}

output "alb_dns_name" {
  description = "API ALB DNS 이름"
  value       = aws_lb.api_alb.dns_name
}

output "ecs_cluster_name" {
  description = "ECS Cluster 이름"
  value       = aws_ecs_cluster.api.name
}

output "ecs_service_name" {
  description = "ECS Service 이름"
  value       = aws_ecs_service.api.name
}
