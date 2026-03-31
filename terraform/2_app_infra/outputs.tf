output "redis_primary_address" {
  description = "ElastiCache Redis 기본 노드 주소 — EC2의 REDIS_HOST"
  value       = aws_elasticache_cluster.redis.cache_nodes[0].address
}

output "redis_port" {
  description = "Redis 포트(기본 6379)"
  value       = aws_elasticache_cluster.redis.port
}
