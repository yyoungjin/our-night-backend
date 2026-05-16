# 기존 ECS/ALB/Redis 등(계정 000000000001) — state 반영용 import.
# ACM 검증 리소스(aws_acm_certificate_validation)는 import 불가 → 첫 apply 에서 생성만 됨.
# 도메인은 기존 인증서와 동일하게 api.ournight.co.kr (variables 기본값). api.alpha 로 옮길 때는 새 ACM+DNS 후 이 블록의 id 를 갱신하거나 제거.
#
# 태스크 정의를 당장 바꾸지 않으려면 실행 중과 동일하게:
#   TF_VAR_ecr_image_tag=<현재 태스크 이미지 태그>
#   (app_client_base_url 기본값은 https://ournight.co.kr)
#
# plan/apply 로 state 에 들어간 뒤에는 이 파일 삭제해도 됩니다.

import {
  to = module.ecs_api.aws_security_group.alb
  id = "sg-00000000000000000"
}

import {
  to = module.ecs_api.aws_security_group.ecs_task
  id = "sg-00000000000000000"
}

import {
  to = module.ecs_api.aws_security_group.redis
  id = "sg-00000000000000000"
}

import {
  to = module.ecs_api.aws_lb.api
  id = "arn:aws:elasticloadbalancing:ap-northeast-2:000000000001:loadbalancer/app/ournight-api-alb/REDACTED"
}

import {
  to = module.ecs_api.aws_lb_target_group.api
  id = "arn:aws:elasticloadbalancing:ap-northeast-2:000000000001:targetgroup/ournight-api-ecs-tg/REDACTED"
}

import {
  to = module.ecs_api.aws_acm_certificate.api
  id = "arn:aws:acm:ap-northeast-2:000000000001:certificate/REDACTED"
}

import {
  to = module.ecs_api.aws_route53_record.cert_validation["api.ournight.co.kr"]
  id = "Z06514351W6PHIHSTJGEF__a36dad5940983f3936514501d12df9c2.api.ournight.co.kr_CNAME"
}

import {
  to = module.ecs_api.aws_lb_listener.https
  id = "arn:aws:elasticloadbalancing:ap-northeast-2:000000000001:listener/app/ournight-api-alb/91e855a8a644c434/b0a63ef7a167bdaa"
}

import {
  to = module.ecs_api.aws_lb_listener.http
  id = "arn:aws:elasticloadbalancing:ap-northeast-2:000000000001:listener/app/ournight-api-alb/91e855a8a644c434/e6c27def4f8dd611"
}

import {
  to = module.ecs_api.aws_route53_record.api_alias
  id = "Z06514351W6PHIHSTJGEF_api.ournight.co.kr_A"
}

import {
  to = module.ecs_api.aws_ecs_cluster.api
  id = "ournight-api-cluster"
}

import {
  to = module.ecs_api.aws_cloudwatch_log_group.api
  id = "/ecs/ournight-api"
}

import {
  to = module.ecs_api.aws_iam_role.execution
  id = "ournight-ecs-task-execution-role"
}

import {
  to = module.ecs_api.aws_iam_role.task
  id = "ournight-ecs-task-role"
}

import {
  to = module.ecs_api.aws_iam_role_policy_attachment.execution_managed
  id = "ournight-ecs-task-execution-role/arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

import {
  to = module.ecs_api.aws_iam_role_policy.execution_ssm
  id = "ournight-ecs-task-execution-role:ournight-ecs-task-execution-ssm"
}

import {
  to = module.ecs_api.aws_iam_role_policy.task_s3
  id = "ournight-ecs-task-role:ournight-ecs-task-s3"
}

import {
  to = module.ecs_api.aws_ecs_task_definition.api
  id = "arn:aws:ecs:ap-northeast-2:000000000001:task-definition/ournight-api:31"
}

import {
  to = module.ecs_api.aws_ecs_service.api
  id = "ournight-api-cluster/ournight-api-service"
}

import {
  to = module.ecs_api.aws_appautoscaling_target.api
  id = "ecs/service/ournight-api-cluster/ournight-api-service/ecs:service:DesiredCount"
}

import {
  to = module.ecs_api.aws_appautoscaling_policy.cpu
  id = "ecs/service/ournight-api-cluster/ournight-api-service/ecs:service:DesiredCount/ournight-api-cpu-target-tracking"
}

import {
  to = module.ecs_api.aws_appautoscaling_policy.memory
  id = "ecs/service/ournight-api-cluster/ournight-api-service/ecs:service:DesiredCount/ournight-api-memory-target-tracking"
}

import {
  to = module.ecs_api.aws_elasticache_subnet_group.redis
  id = "ournight-redis-subnet"
}

import {
  to = module.ecs_api.aws_elasticache_cluster.redis
  id = "ournight-redis"
}
