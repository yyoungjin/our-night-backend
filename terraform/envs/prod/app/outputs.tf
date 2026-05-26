output "alb_dns_name" { value = module.ecs_api.alb_dns_name }
output "ecs_cluster_name" { value = module.ecs_api.ecs_cluster_name }
output "ecs_service_name" { value = module.ecs_api.ecs_service_name }
output "container_name" { value = module.ecs_api.container_name }
output "response_time_warning_sns_topic_arn" {
  value = module.ecs_api.response_time_warning_sns_topic_arn
}
