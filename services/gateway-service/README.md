# gateway-service

The single entry point for the platform. A reactive **Spring Cloud Gateway** that validates JWTs,
rate-limits auth endpoints, propagates correlation IDs, and trips a circuit breaker to a fallback
when a downstream is unhealthy.

- **Port:** `8080`
- **Stack:** Spring Boot 3.3, Spring Cloud Gateway (reactive), Spring Security 6 resource server,
  Resilience4j, Redis

## Responsibilities

- **Routing** (with `StripPrefix` where noted):

  | Predicate | Routes to | Notes |
  |-----------|-----------|-------|
  | `/auth/**` | auth-service `:9000` | `StripPrefix=1` (`/auth/oauth2/token` → `/oauth2/token`) |
  | `/api/v1/wallets/**` | wallet-service `:9100` | |
  | `/api/v1/transactions/**` | transaction-service `:9200` | |

- **JWT validation** — resource server validates RS256 tokens against auth-service's JWKS.
- **Rate limiting** — Redis-backed `RequestRateLimiter`; auth endpoints are limited tighter than the
  rest (registration/token vs. general traffic).
- **Correlation IDs** — injects/propagates a request correlation ID for cross-service tracing.
- **Resilience** — Resilience4j circuit breakers with a `/fallback` route returning RFC 7807 problem
  responses.
- **CORS** — explicit allowlist, no wildcards.

## Environment variables

| Variable | Default | Description |
|----------|---------|-------------|
| `AUTH_SERVICE_URI` | `http://localhost:9000` | auth-service base URI |
| `WALLET_SERVICE_URI` | `http://localhost:9100` | wallet-service base URI |
| `TRANSACTION_SERVICE_URI` | `http://localhost:9200` | transaction-service base URI |
| `AUTH_JWK_SET_URI` | `http://localhost:9000/oauth2/jwks` | JWKS endpoint for token validation |
| `REDIS_HOST` | `localhost` | Redis host (rate limiter) |
| `REDIS_PORT` | `6379` | Redis port |
| `GATEWAY_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | CORS allowlist |

## Run locally

```bash
docker compose up -d                                  # mongo + kafka + redis
./mvnw spring-boot:run -pl services/gateway-service -Dspring-boot.run.profiles=local
# gateway on http://localhost:8080
```

## Run tests

```bash
./mvnw -pl services/gateway-service test
./mvnw -pl services/gateway-service verify    # integration tests (needs Docker)
```
