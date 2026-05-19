# AWS ECR / Docker — 환경에 맞게 덮어쓰기: make ECR_REPO=... IMAGE_TAG=...
AWS_REGION      ?= ap-northeast-2
AWS_ACCOUNT_ID  ?= 000000000001
# 로컬 빌드 태그와 ECR 리포지토리 이름은 별개 (ECR에는 보통 서비스명으로 생성)
ECR_REPO        ?= ournight-api-server
LOCAL_IMAGE     ?= ournight-api-server
IMAGE_TAG       ?= amd64

ECR_REGISTRY := $(AWS_ACCOUNT_ID).dkr.ecr.$(AWS_REGION).amazonaws.com
ECR_IMAGE    := $(ECR_REGISTRY)/$(ECR_REPO):$(IMAGE_TAG)
BUILD_COMMIT ?= $(shell git rev-parse HEAD 2>/dev/null || echo unknown)
BUILD_TIME   ?= $(shell date -u +"%Y-%m-%dT%H:%M:%SZ")

.PHONY: ecr-login docker-build docker-tag ecr-push ecr-release docker-buildx-push deploy-alpha terraform-plan-alpha terraform-apply-alpha

# 1. ECR 로그인 (AWS CLI 자격 증명 → Docker)
ecr-login:
	aws ecr get-login-password --region $(AWS_REGION) | docker login --username AWS --password-stdin $(ECR_REGISTRY)

# 2. 로컬 이미지 빌드 (linux/amd64, 로컬 Docker에 로드)
docker-build:
	docker build --platform linux/amd64 \
		--build-arg BUILD_VERSION=$(IMAGE_TAG) \
		--build-arg BUILD_COMMIT=$(BUILD_COMMIT) \
		--build-arg BUILD_TIME=$(BUILD_TIME) \
		-t $(LOCAL_IMAGE):$(IMAGE_TAG) --load .

# 3. ECR 주소로 태그
docker-tag:
	docker tag $(LOCAL_IMAGE):$(IMAGE_TAG) $(ECR_IMAGE)

# 4. ECR로 푸시
ecr-push:
	docker push $(ECR_IMAGE)

# 전체: 로그인 → 빌드 → 태그 → 푸시
ecr-release: ecr-login docker-build docker-tag ecr-push

# EC2에서 실행: IMAGE_TAG=<tag> make deploy-alpha
deploy-alpha:
	@test -n "$(IMAGE_TAG)" || (echo "Usage: make deploy-alpha IMAGE_TAG=<tag>" >&2; exit 64)
	./scripts/deploy-alpha.sh $(IMAGE_TAG)

# Terraform alpha — 로컬 터미널, export TF_VAR_db_password=... 후 실행
terraform-plan-alpha:
	PLAN_ONLY=1 ./scripts/terraform-apply-alpha.sh

terraform-apply-alpha:
	./scripts/terraform-apply-alpha.sh
