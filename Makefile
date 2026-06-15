# SecureBank developer convenience targets.
# Java services are run with the `local` Spring profile, which targets the
# docker-compose infra (see docker-compose.yml).

MVNW := ./mvnw
RUN_PROFILE := -Dspring-boot.run.profiles=local

.PHONY: help infra-up infra-down infra-logs run-auth run-gateway run-wallet run-transaction run-notification run-frontend test test-notification test-frontend register-spa-client k8s-images k8s-local k8s-forward k8s-down

KIND_CLUSTER := securebank
SERVICES := auth-service gateway-service wallet-service transaction-service notification-service frontend

help: ## List available targets
	@grep -E '^[a-zA-Z0-9_-]+:.*?## .*$$' $(MAKEFILE_LIST) | \
		awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-14s\033[0m %s\n", $$1, $$2}'

infra-up: ## Start local infrastructure (mongo, kafka, redis, kafka-ui)
	docker compose up -d

infra-down: ## Stop local infrastructure (keeps volumes)
	docker compose down

infra-logs: ## Tail infrastructure logs
	docker compose logs -f

run-auth: ## Run auth-service (http://localhost:9000)
	$(MVNW) spring-boot:run -pl services/auth-service $(RUN_PROFILE)

run-gateway: ## Run gateway-service (http://localhost:8080)
	$(MVNW) spring-boot:run -pl services/gateway-service $(RUN_PROFILE)

run-wallet: ## Run wallet-service (http://localhost:9100)
	$(MVNW) spring-boot:run -pl services/wallet-service $(RUN_PROFILE)

run-transaction: ## Run transaction-service (http://localhost:9200)
	$(MVNW) spring-boot:run -pl services/transaction-service $(RUN_PROFILE)

run-notification: ## Run notification-service (Node; health on :3000)
	cd services/notification-service && npm install && npm run build && npm start

run-frontend: ## Run the React SPA dev server (http://localhost:5173)
	cd frontend && npm install && npm run dev

register-spa-client: ## Register the SPA OAuth2 client via the auth-service admin endpoint
	./scripts/register-spa-client.sh

test-notification: ## Run notification-service tests (Node)
	cd services/notification-service && npm install && npm test

test-frontend: ## Run the React SPA tests (Vitest)
	cd frontend && npm install && npm test

test: ## Run all module tests (Java services + Node notification-service)
	$(MVNW) -f services/auth-service/pom.xml test
	$(MVNW) -f services/gateway-service/pom.xml test
	$(MVNW) -f services/wallet-service/pom.xml test
	$(MVNW) -f services/transaction-service/pom.xml test
	cd services/notification-service && npm install && npm test

k8s-images: ## Build all container images (Java services use the repo root as build context)
	docker build -f services/auth-service/Dockerfile -t securebank/auth-service:latest .
	docker build -f services/gateway-service/Dockerfile -t securebank/gateway-service:latest .
	docker build -f services/wallet-service/Dockerfile -t securebank/wallet-service:latest .
	docker build -f services/transaction-service/Dockerfile -t securebank/transaction-service:latest .
	docker build -t securebank/notification-service:latest services/notification-service
	docker build -t securebank/frontend:latest frontend

k8s-local: k8s-images ## kind cluster + load images + helm install (values-local) + wait + print gateway URL
	@kind get clusters | grep -qx $(KIND_CLUSTER) || kind create cluster --name $(KIND_CLUSTER)
	@for img in $(SERVICES); do kind load docker-image securebank/$$img:latest --name $(KIND_CLUSTER); done
	helm upgrade --install securebank infra/helm/securebank \
		-f infra/helm/securebank/values-local.yaml \
		--namespace securebank --create-namespace --wait --timeout 12m
	kubectl -n securebank get pods
	@echo ""
	@echo "Next: run 'make k8s-forward' to open the app at http://localhost:5173"

k8s-forward: ## Port-forward gateway/auth/frontend and print the demo URL + seeded logins
	./scripts/port-forward.sh

k8s-down: ## Delete the local kind cluster
	kind delete cluster --name $(KIND_CLUSTER)
