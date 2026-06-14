# SecureBank developer convenience targets.
# Java services are run with the `local` Spring profile, which targets the
# docker-compose infra (see docker-compose.yml).

MVNW := ./mvnw
RUN_PROFILE := -Dspring-boot.run.profiles=local

.PHONY: help infra-up infra-down infra-logs run-auth run-gateway run-wallet run-transaction run-notification run-frontend test test-notification test-frontend register-spa-client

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
