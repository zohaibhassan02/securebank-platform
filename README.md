# SecureBank — Digital Banking Authentication Platform

A microservices-based digital banking platform whose headline component is a custom OAuth2/OIDC authentication service. It demonstrates enterprise-grade patterns end to end: Spring Boot microservices behind a reactive Spring Cloud Gateway, Kafka event streaming, MongoDB persistence with a Redis token/rate-limit cache, a React + TypeScript SPA using the OAuth2/PKCE flow, and Kubernetes/Helm deployment with GitHub Actions CI/CD. Security posture, code quality, and documentation are treated as first-class deliverables.

## Quick start

Bring up the local infrastructure (MongoDB, Kafka, Redis, Kafka UI):

```bash
docker compose up -d
```

Confirm everything is healthy:

```bash
docker compose ps
```

| Component | Address | Notes |
|-----------|---------|-------|
| MongoDB   | `localhost:27017` | databases `auth_db`, `wallet_db`, `transaction_db` created on first start |
| Kafka     | `localhost:29092` | external listener for host-side clients (in-cluster: `kafka:9092`) |
| Redis     | `localhost:6379`  | token cache / rate limiting |
| Kafka UI  | http://localhost:8090 | topic/consumer inspection |

Then run the services. **Start with `auth-service`** — it is the OAuth2 authorization server that the gateway and resource services depend on for token issuance and validation. Run it with the `local` profile, which targets the compose infra above:

```bash
./mvnw spring-boot:run -pl services/auth-service -Dspring-boot.run.profiles=local
```

The `local` profile ships a dev-only signing-key master key so the service starts with no extra setup. For any non-local environment, generate a real one (`openssl rand -base64 32`) and supply it via `AUTH_MASTER_KEY`. The service listens on `http://localhost:9000` (OpenAPI UI at `/swagger-ui.html`).

Run the Java test suite for the service (unit tests plus a Testcontainers integration test that needs Docker):

```bash
./mvnw verify -pl services/auth-service
```

Tear the infrastructure back down:

```bash
docker compose down        # stop containers, keep data volumes
docker compose down -v     # also wipe the MongoDB / Kafka / Redis volumes
```

> All services are implemented: `auth-service` (OAuth2/OIDC server), `gateway-service` (reactive API gateway), `wallet-service` (resource server over `auth.events` / `wallet.events`), `transaction-service` (peer-to-peer transfers as an event-driven saga over `transaction.events`), and `notification-service` (Node.js + TypeScript Kafka consumer that turns auth/transaction events into notifications, with a `notification.dlq` dead-letter topic). The `frontend/` React + TypeScript SPA demonstrates the OAuth2 Authorization Code + PKCE flow (OIDC directly against auth-service; wallet/transaction APIs through the gateway). See [`ARCHITECTURE.md`](./ARCHITECTURE.md) for conventions.

### Running the frontend

Bring up the infra and the Java services (auth on `:9000`, gateway on `:8080`, wallet, transaction — all with the `local` profile so the SPA OAuth2 client is seeded), then:

```bash
cd frontend && cp .env.local.example .env.local && npm install && npm run dev   # http://localhost:5173
```

The `local` profile seeds the `securebank-spa` public client (redirect URI `http://localhost:5173/callback`) plus demo users (`admin@securebank.local` / `demo@securebank.local`). To (re)register the client via the admin endpoint instead, run `make register-spa-client`.

## Trying the auth flow with curl

With the infra up and `auth-service` running on `:9000`, you can exercise the OAuth2 flows end to end. The examples assume [`jq`](https://stedolan.github.io/jq/) for readability.

### 1. Register a user

```bash
curl -s -X POST http://localhost:9000/api/v1/users/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"alice@example.com","password":"sup3r-secret-passphrase"}' | jq
```

### 2. Register OAuth2 clients (admin)

Admin endpoints require a `ROLE_ADMIN` access token. Promote a user to admin directly in Mongo for local testing:

```bash
docker exec -it securebank-mongo mongosh auth_db --eval \
  'db.user.updateOne({email:"alice@example.com"},{$set:{roles:["USER","ADMIN"]}})'
```

Obtain an admin token via the authorization-code flow below, then register a **confidential** service client and a **public** SPA (PKCE) client:

```bash
# Confidential client for service-to-service (client_credentials)
curl -s -X POST http://localhost:9000/api/v1/admin/clients \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H 'Content-Type: application/json' \
  -d '{"clientId":"service-client","publicClient":false,
       "allowedGrantTypes":["client_credentials"],"allowedScopes":["wallet.read"]}' | jq
# -> returns clientSecret ONCE; capture it.

# Public SPA client for the browser (authorization_code + PKCE)
curl -s -X POST http://localhost:9000/api/v1/admin/clients \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H 'Content-Type: application/json' \
  -d '{"clientId":"spa-client","publicClient":true,
       "allowedGrantTypes":["authorization_code","refresh_token"],
       "allowedScopes":["openid","profile"],
       "redirectUris":["http://localhost:5173/callback"]}' | jq
```

### 3. Client Credentials grant (service-to-service)

```bash
curl -s -X POST http://localhost:9000/oauth2/token \
  -u 'service-client:THE_CLIENT_SECRET' \
  -d 'grant_type=client_credentials' \
  -d 'scope=wallet.read' | jq
```

### 4. Authorization Code + PKCE (the SPA flow)

```bash
# a) Generate a PKCE verifier and its S256 challenge
CODE_VERIFIER=$(openssl rand -base64 32 | tr -d '=+/' | cut -c1-43)
CODE_CHALLENGE=$(printf '%s' "$CODE_VERIFIER" | openssl dgst -binary -sha256 | openssl base64 | tr '+/' '-_' | tr -d '=')

# b) In a browser, hit the authorize endpoint (you'll be sent to the login page first):
echo "http://localhost:9000/oauth2/authorize?response_type=code&client_id=spa-client&scope=openid%20profile&redirect_uri=http://localhost:5173/callback&code_challenge=$CODE_CHALLENGE&code_challenge_method=S256&state=xyz"
# Log in as alice@example.com, then copy the `code` query param from the redirect URL.

# c) Exchange the code (+ verifier) for tokens — no client secret, this is a public client:
curl -s -X POST http://localhost:9000/oauth2/token \
  -d 'grant_type=authorization_code' \
  -d 'client_id=spa-client' \
  -d "code=PASTE_CODE_HERE" \
  -d 'redirect_uri=http://localhost:5173/callback' \
  -d "code_verifier=$CODE_VERIFIER" | jq
```

### 5. Call a protected resource and rotate the refresh token

```bash
# Current user from the access token's subject
curl -s http://localhost:9000/api/v1/users/me -H "Authorization: Bearer $ACCESS_TOKEN" | jq

# Rotate: each refresh returns a NEW refresh token; the old one is single-use
curl -s -X POST http://localhost:9000/oauth2/token \
  -d 'grant_type=refresh_token' -d 'client_id=spa-client' \
  -d "refresh_token=$REFRESH_TOKEN" | jq
```

Replaying an already-rotated refresh token is treated as theft: the entire token family is revoked, a `SUSPICIOUS_ACTIVITY` event is published to `auth.events`, and the endpoint returns **401**.

### Discovery & keys

```bash
curl -s http://localhost:9000/.well-known/openid-configuration | jq   # OIDC metadata
curl -s http://localhost:9000/oauth2/jwks | jq                        # public signing keys (JWK set)
```

## Architecture

```
[ React SPA ] → [ Spring Cloud Gateway ] → ┌→ auth-service        (Spring Authorization Server + MongoDB)
                                            ├→ wallet-service      (Spring Boot + MongoDB)
                                            └→ transaction-service (Spring Boot + MongoDB)

Kafka topics: auth.events, wallet.events, transaction.events
notification-service (Node/TS) consumes auth.events + transaction.events
```

### Repository layout

```
.
├── ARCHITECTURE.md                   # build plan, conventions, security non-negotiables
├── docker-compose.yml                # local infra: mongo, kafka, redis, kafka-ui
├── pom.xml                           # parent aggregator for the Java services
├── services/
│   ├── auth-service/                 # Spring Boot — OAuth2 authorization server
│   ├── gateway-service/              # Spring Cloud Gateway (reactive)
│   ├── wallet-service/               # Spring Boot resource server
│   ├── transaction-service/          # Spring Boot resource server
│   └── notification-service/         # Node.js + TS Kafka consumer
├── frontend/                         # React + TS + Vite SPA (OAuth2/PKCE)
├── infra/
│   ├── k8s/                          # raw Kubernetes manifests
│   ├── helm/                         # Helm charts per service + umbrella chart
│   └── mongo/                        # local Mongo init scripts
└── .github/workflows/                # CI/CD pipelines
```

_Detailed component documentation will be added as the platform is built out._
