# SecureBank — Digital Banking Platform

SecureBank is a **microservices digital-banking platform** built around a **custom OAuth2 / OpenID
Connect authorization server**. A React single-page app lets a user register, sign in (Authorization
Code + PKCE), fund a wallet, and transfer money to another user; behind it, five backend services
collaborate over HTTP and Apache Kafka, persisting to MongoDB and rate-limiting through Redis.

The goal of the project is to demonstrate, end to end, the patterns a real digital-banking
authentication team works with: a from-scratch OAuth2 server (not a black-box IdP), event-driven
microservices, a saga for cross-service money movement, full containerization, a Kubernetes/Helm
deployment, and a security-scanning CI/CD pipeline. Security posture, tests, and documentation are
treated as first-class deliverables.

> This is a personal/portfolio project. The patterns are production-shaped and the security logic is
> real and reviewable, but it has **not** had a professional security audit — see
> [Known limitations](#known-limitations--future-work).

---

## Architecture at a glance

```mermaid
flowchart LR
  SPA["React SPA<br/>(OAuth2 PKCE)"] -->|REST + Bearer JWT| GW["Spring Cloud Gateway<br/>routing · JWT validation · rate limit · CORS"]
  SPA -. "OAuth2 / OIDC (direct)" .-> AUTH
  GW --> WAL["wallet-service"]
  GW --> TXN["transaction-service"]
  AUTH["auth-service<br/>OAuth2 Authorization Server"]
  AUTH -. "auth.events" .-> K[("Kafka")]
  TXN -. "transaction.events" .-> K
  WAL -. "wallet.events" .-> K
  K -. consumes .-> NOTIF["notification-service<br/>(Node/TS)"]
  AUTH --- M[("MongoDB")]
  WAL --- M
  TXN --- M
  AUTH --- R[("Redis")]
  GW --- R
```

| Service | Port | Stack | Responsibility |
|---------|------|-------|----------------|
| **auth-service** | 9000 | Spring Boot, Spring Authorization Server, MongoDB, Kafka | Custom OAuth2/OIDC server: login, tokens, JWKS, users, OAuth clients, audit events |
| **gateway-service** | 8080 | Spring Cloud Gateway (reactive), Redis | Single entry point for the resource APIs: routing, JWT validation, rate limiting, CORS |
| **wallet-service** | 9100 | Spring Boot, MongoDB, Kafka | Wallet balances + ledger; debit/credit legs of the transfer saga |
| **transaction-service** | 9200 | Spring Boot, MongoDB, Kafka | Orchestrates transfers as a saga; idempotent |
| **notification-service** | 3000 | Node 20, TypeScript, KafkaJS | Consumes events, sends mock notifications (welcome, transfer confirmations) |
| **frontend** | 5173 | React 18, TypeScript, Vite, `oidc-client-ts` | The SPA — register, sign in (PKCE), deposit, transfer, admin |

Each service has its own README with endpoints, environment variables, and run/test instructions:
[auth](services/auth-service/README.md) ·
[gateway](services/gateway-service/README.md) ·
[wallet](services/wallet-service/README.md) ·
[transaction](services/transaction-service/README.md) ·
[notification](services/notification-service/README.md) ·
[frontend](frontend/README.md).

---

## How it works

### 1. Authentication (Authorization Code + PKCE)

The SPA is a **public OAuth2 client** (no client secret) and talks to `auth-service` directly for the
OIDC flow:

```mermaid
sequenceDiagram
  participant U as User (SPA)
  participant A as auth-service
  U->>A: GET /oauth2/authorize (response_type=code, code_challenge)
  A-->>U: login page
  U->>A: POST /login (email + password)
  A-->>U: 302 redirect_uri?code=AUTH_CODE
  U->>A: POST /oauth2/token (code, code_verifier)
  A->>A: verify code_verifier against code_challenge (PKCE)
  A-->>U: access_token (RS256 JWT) + refresh_token + id_token
```

The access token is an **RS256-signed JWT** carrying the user's `roles`. Services validate it by
fetching the signing keys from `auth-service`'s **JWKS endpoint** (`/oauth2/jwks`) — no shared secret.
Passwords are hashed with **Argon2id**.

### 2. Refresh-token rotation with theft detection

Refresh tokens are stored **hashed**, are **single-use**, and **rotate** on every use. All tokens
descended from one login share a *family*. If an already-consumed refresh token is presented again
(the signature of a stolen token being replayed), the **entire family is revoked**, forcing
re-authentication. (See [ADR-002](docs/ADRs/ADR-002-refresh-token-rotation.md).)

### 3. Calling the resource APIs

For wallet and transaction operations, the SPA sends the access token as a `Bearer` header **through
the gateway** (`localhost:8080`). The gateway validates the JWT, enforces Redis-backed rate limits,
propagates a correlation ID, and routes to the right service. The resource services independently
validate the JWT signature via JWKS. (OIDC and registration calls go **directly** to `auth-service`
on `localhost:9000`; only `/api/v1/wallets/**` and `/api/v1/transactions/**` go through the gateway.)

### 4. Event-driven provisioning and the transfer saga

Kafka decouples the services:

- On **registration**, `auth-service` emits to `auth.events`; `wallet-service` consumes it and
  provisions a wallet. `notification-service` consumes it and "sends" a welcome email (logged).
- A **transfer** is an **orchestration saga** owned by `transaction-service`:

```mermaid
sequenceDiagram
  participant TX as transaction-service
  participant K as Kafka
  participant W as wallet-service
  TX->>TX: validate + resolve recipient (auth lookup), persist transfer = PENDING
  TX->>K: emit TRANSFER_REQUESTED
  K->>W: consume
  W->>W: debit sender, credit recipient (idempotent)
  W->>K: emit TRANSFER_COMPLETED / TRANSFER_FAILED
  K->>TX: consume result
  TX->>TX: mark transfer COMPLETED / FAILED
```

The API returns `PENDING` immediately and the terminal state is reconciled from the result event
(eventual consistency). An `Idempotency-Key` header makes `POST /transfers` safe to retry. (See
[ADR-004](docs/ADRs/ADR-004-saga-transfers.md).)

### 5. Roles

Accounts carry roles (`USER`, `ADMIN`). `ROLE_ADMIN` unlocks admin endpoints
(`GET /api/v1/admin/users`, `POST /api/v1/admin/clients`) and an **Admin** page in the SPA that lists
all users. Regular users never see it, and the API enforces the role server-side.

---

## Tech stack

| Area | Choice |
|------|--------|
| Language / framework | Java 17, Spring Boot 3.5, Spring Cloud 2025.0, Spring Security 6 |
| Authorization server | Spring Authorization Server 1.5 (RS256, JWKS, PKCE, RP-initiated logout) |
| API gateway | Spring Cloud Gateway (reactive) |
| Datastores | MongoDB 7 (primary) · Redis 7 (rate limiting) |
| Messaging | Apache Kafka (KRaft mode, no ZooKeeper) |
| Frontend | React 18 + TypeScript + Vite, `oidc-client-ts`, TanStack Query, Tailwind |
| Polyglot service | Node 20 + TypeScript (notification-service), KafkaJS, Fastify, Zod |
| Containers | Docker, multi-stage builds, non-root, layered Spring Boot jars |
| Orchestration | Kubernetes (kind/minikube locally), Helm 3 |
| CI/CD | GitHub Actions → GHCR (Trivy, Semgrep, cosign, chart-releaser) |
| Observability | Micrometer + Prometheus metrics, structured JSON logs |
| Testing | JUnit 5, Mockito, Testcontainers, WireMock; Jest; Vitest + React Testing Library |

---

## Run it yourself

There are two ways to run SecureBank locally. The **kind** path runs the whole production-shaped stack
in Kubernetes and is the recommended way to see it working. The **dev** path runs the services
directly for faster iteration.

### Option A — full stack on Kubernetes (kind), recommended

**Prerequisites** (only these — the service images build inside Docker, so you don't need a local JDK
or Node):

- [Docker](https://docs.docker.com/get-docker/)
- [kind](https://kind.sigs.k8s.io/docs/user/quick-start/#installation)
- [`kubectl`](https://kubernetes.io/docs/tasks/tools/)
- [Helm 3](https://helm.sh/docs/intro/install/)
- `make` (preinstalled on macOS/Linux)

On macOS: `brew install kind kubectl helm` (Docker Desktop provides Docker).

**Steps:**

```bash
git clone https://github.com/zohaibhassan02/securebank-platform.git
cd securebank-platform

# 1. Build all images, create the kind cluster, load images, and Helm-install the stack.
#    (First run pulls base images + builds with Maven inside Docker — give it a few minutes.)
make k8s-local

# 2. Port-forward the gateway, auth-service, and frontend, and print the URL + logins.
#    Leave this running; Ctrl-C stops it.
make k8s-forward
```

Now open **http://localhost:5173** and either register a new account or sign in with a seeded one:

| Role | Email | Password |
|------|-------|----------|
| User | `demo@securebank.local` | `demo-password-123` |
| Admin | `admin@securebank.local` | `admin-password-123` |

**Walk through the app:** sign in → **Add funds** (deposit) to fund your wallet → **Transfer** to
another registered account (e.g. `admin@securebank.local`) → watch the balance update and the
transaction appear → sign out. As admin, an **Admin** button shows a table of all users.

Tear down when you're done:

```bash
make k8s-down    # delete the kind cluster
```

> The three forwarded ports are fixed (`:8080` gateway, `:9000` auth/OIDC authority, `:5173` SPA with
> the `/callback` redirect) because the SPA bundle and the seeded OAuth client expect exactly those.
> The local Helm values set the token issuer to `http://localhost:9000` so the browser's OIDC checks
> pass. Visiting `http://localhost:9000` directly shows a Spring "Whitelabel" page — that's expected;
> it's the OAuth/OIDC API server, not a web page. The deployment runbook (install/upgrade/rollback/
> logs) is in [`infra/README.md`](infra/README.md).

### Option B — services directly, for development

**Prerequisites:** Docker (for the infra), **JDK 17**, **Node 20**. Maven is provided via the `./mvnw`
wrapper.

```bash
# 1. Start MongoDB + Kafka + Redis (and Kafka UI on :8090) via docker-compose.
docker compose up -d

# 2. Run each Java service with the `local` Spring profile (separate terminals or background).
make run-auth          # http://localhost:9000
make run-gateway       # http://localhost:8080
make run-wallet        # http://localhost:9100
make run-transaction   # http://localhost:9200
make run-notification  # Node consumer, health on :3000

# 3. Run the SPA dev server.
make run-frontend      # http://localhost:5173
```

The `local` profile seeds the same demo accounts and points the OIDC issuer at `localhost:9000`, so
the browser flow works the same as Option A. Stop the infra with `docker compose down`.

---

## Project structure

```
securebank-platform/
├── services/
│   ├── auth-service/          # OAuth2/OIDC authorization server (Spring)
│   ├── gateway-service/       # Spring Cloud Gateway (reactive)
│   ├── wallet-service/        # balances + ledger (Spring)
│   ├── transaction-service/   # transfer saga orchestrator (Spring)
│   └── notification-service/  # Kafka consumer (Node/TypeScript)
├── frontend/                  # React + TypeScript SPA (Vite)
├── infra/
│   ├── k8s/                   # raw Kubernetes manifests (reference)
│   └── helm/securebank/       # umbrella Helm chart + per-service subcharts
├── docs/
│   ├── ADRs/                  # architecture decision records
│   └── SECURITY.md            # threat model
├── gitops/staging/            # values file bumped by the GitOps deploy workflow
├── .github/workflows/         # CI/CD pipelines
├── docker-compose.yml         # local infra: mongo, kafka, redis, kafka-ui
├── Makefile                   # build / run / test / k8s convenience targets
└── pom.xml                    # Maven parent (aggregates the Java services)
```

---

## Testing

```bash
./mvnw verify                                   # Java services: unit + integration + JaCoCo coverage
cd services/notification-service && npm test    # Jest (unit + Testcontainers integration)
cd frontend && npm test                         # Vitest + React Testing Library
```

- **Unit** — service-layer behavior with JUnit 5 + Mockito (Java) and Jest / Vitest (Node, frontend).
- **Integration** — Testcontainers spins up **real MongoDB + Kafka**; cross-service HTTP is stubbed
  with **WireMock** (e.g. the transaction → auth recipient lookup). These require Docker; the unit
  tests and `npm run test:unit` do not.
- **End-to-end** — the full register → PKCE login → deposit → transfer → logout flow is exercised on
  a kind cluster.

---

## CI/CD

GitHub Actions workflows in [`.github/workflows/`](.github/workflows):

| Workflow | Trigger | What it does |
|----------|---------|--------------|
| **ci.yml** | PR + push to `main` | Path-filtered builds (`dorny/paths-filter`); per changed service: `mvn verify` + JaCoCo artifact, or `npm ci` / `test` / `lint` (+ `build` for the frontend); Trivy filesystem scan; Semgrep SAST (OWASP + Java) |
| **build-and-push.yml** | push to `main`, tag `v*.*.*` | Build all images → push to `ghcr.io/<owner>/securebank-<service>` (short-SHA / branch / semver tags) → Trivy image scan (fails on HIGH/CRITICAL) → keyless **cosign** image signing (OIDC) |
| **helm-publish.yml** | tag `v*.*.*` | Lint + package the umbrella chart → publish to a GitHub Pages Helm repo (`helm/chart-releaser-action`) |
| **deploy-staging.yml** | manual dispatch | GitOps pattern: bump the image tag in `gitops/staging/values.yaml` and open a PR (no direct cluster access) |

Images are non-root and signed; supply-chain scanning runs on both source and built images. The
image vulnerability gate is kept green by upgrading dependencies (the stack was moved Spring Boot
3.3 → 3.5 to clear CVEs only fixed on the newer line).

---

## Security & design notes

- **Threat model:** [`docs/SECURITY.md`](docs/SECURITY.md) maps the top threats (token theft, replay,
  CSRF, brute force, account enumeration, JWT confusion, IDOR, insecure deserialization) to how this
  project mitigates each.
- **Architecture decisions:** [`docs/ADRs/`](docs/ADRs) —
  [custom auth server vs Keycloak](docs/ADRs/ADR-001-custom-auth-server.md),
  [refresh-token rotation + theft detection](docs/ADRs/ADR-002-refresh-token-rotation.md),
  [MongoDB over PostgreSQL](docs/ADRs/ADR-003-mongodb-over-postgres.md),
  [orchestration saga for transfers](docs/ADRs/ADR-004-saga-transfers.md).

---

## Known limitations & future work

Being honest about what this is and isn't:

- **Not security-audited.** The patterns are sound, but don't ship the auth server as-is. Dev defaults
  (`AUTH_MASTER_KEY`, seeded credentials, the `localhost` issuer) are clearly marked dev-only.
- **No account lockout / MFA.** Gateway rate limiting + Argon2id are in place; per-account lockout,
  CAPTCHA, and MFA are future work.
- **Observability is partial.** Prometheus metrics (`/actuator/prometheus`) and structured JSON logs
  are wired; distributed tracing (OpenTelemetry) is not yet connected end to end.
- **Eventual consistency on transfers.** A just-initiated transfer reads as `PENDING` until the saga
  settles; compensation logic is intentionally minimal.
- **Local infra is single-node and ephemeral.** The bundled Helm `infra` subchart (Mongo/Kafka/Redis)
  uses `emptyDir` — for the demo only; production would use managed / HA datastores.
- **No public deployment.** The app runs locally (kind or docker-compose); there is no hosted
  environment. The CI/CD pipeline publishes images and charts but does not deploy to a live cluster.

---

## License

[MIT](LICENSE) © Zohaib Hassan
