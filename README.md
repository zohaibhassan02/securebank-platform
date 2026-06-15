# SecureBank — Digital Banking Authentication Platform

A microservices digital-banking platform whose **headline component is a custom OAuth2/OIDC
authorization server**. It demonstrates an enterprise-grade slice end to end: Spring Boot services
behind a reactive Spring Cloud Gateway, Kafka event streaming, MongoDB persistence with a Redis
rate-limit cache, a React + TypeScript SPA using OAuth2 **Authorization Code + PKCE**, and full
containerization with Kubernetes/Helm and GitHub Actions CI/CD. Security posture, code quality, and
documentation are treated as first-class deliverables.

> Portfolio project. Patterns are production-shaped, but it has not had a professional security audit
> — see [Known limitations](#known-limitations--future-work).

```mermaid
flowchart LR
  SPA["React SPA<br/>(PKCE)"] -->|REST + Bearer JWT| GW["Spring Cloud Gateway<br/>JWT validation · rate limit · CORS"]
  SPA -. "OAuth2 / OIDC" .-> AUTH
  GW --> AUTH["auth-service<br/>OAuth2 Authorization Server"]
  GW --> WAL["wallet-service"]
  GW --> TXN["transaction-service"]
  AUTH -. "auth.events" .-> K[("Kafka")]
  WAL -. "wallet.events" .-> K
  TXN -. "transaction.events" .-> K
  K -. consumes .-> NOTIF["notification-service<br/>(Node/TS)"]
  AUTH --- M[("MongoDB")]
  WAL --- M
  TXN --- M
  GW --- R[("Redis")]
```

## Why this project

- **Auth done from the inside out.** A real OAuth2/OIDC server (Spring Authorization Server) with
  RS256 JWTs, JWKS, PKCE, and **refresh-token rotation with family-based theft detection** — not a
  black-box IdP. The security-critical logic is reviewable in-repo.
- **Distributed-systems patterns that actually run.** Event-driven choreography over Kafka, an
  **orchestration saga** for cross-service money transfers with idempotency, a polyglot (Node)
  consumer, and a reactive API gateway.
- **Productionization, not just code.** Multi-stage non-root images, a Helm umbrella chart, a verified
  end-to-end run on kind, and a CI/CD pipeline with coverage, SCA/SAST scanning, image signing, and a
  GitOps-style deploy.

## Tech stack

| Area | Choice |
|------|--------|
| Language / framework | Java 17, Spring Boot 3.3, Spring Cloud 2023.0, Spring Security 6 |
| Authorization server | Spring Authorization Server 1.3 (RS256, JWKS, PKCE) |
| API gateway | Spring Cloud Gateway (reactive) |
| Datastore | MongoDB 7 (primary) · Redis 7 (rate limiting) |
| Messaging | Apache Kafka (KRaft, no ZooKeeper) |
| Frontend | React 18 + TypeScript + Vite, `oidc-client-ts` |
| Polyglot service | Node 20 + TypeScript (notification-service) |
| Containers | Docker, multi-stage, non-root, layered Spring jars |
| Orchestration | Kubernetes (kind/minikube local), Helm 3 |
| CI/CD | GitHub Actions → GHCR (Trivy, Semgrep, cosign, chart-releaser) |
| Observability | Micrometer + Prometheus metrics, structured JSON logs |
| Testing | JUnit 5, Mockito, Testcontainers, WireMock; Jest; Vitest + RTL |

## Quick start

The whole stack on a local [kind](https://kind.sigs.k8s.io/) cluster, in two commands:

```bash
make k8s-local                                                   # build images, create cluster, helm install
kubectl -n securebank port-forward svc/gateway-service 8080:8080 # gateway on http://localhost:8080
```

Then exercise it (register → PKCE login → deposit → transfer). See
[`infra/README.md`](infra/README.md) for the deployment runbook.

<details>
<summary>Alternative: run services directly for development</summary>

```bash
docker compose up -d                                             # MongoDB + Kafka + Redis (+ Kafka UI)
./mvnw -pl services/auth-service spring-boot:run -Dspring-boot.run.profiles=local
# repeat for gateway-service / wallet-service / transaction-service; see the Makefile run-* targets
cd frontend && npm ci && npm run dev                             # SPA on http://localhost:5173
```
</details>

## Services

| Service | Port | Role | Docs |
|---------|------|------|------|
| **auth-service** | 9000 | Custom OAuth2/OIDC authorization server (the headline) | [README](services/auth-service/README.md) |
| **gateway-service** | 8080 | Reactive gateway: routing, JWT validation, rate limiting, CORS | [README](services/gateway-service/README.md) |
| **wallet-service** | 9100 | Balances + ledger; debit/credit in the transfer saga | [README](services/wallet-service/README.md) |
| **transaction-service** | 9200 | Transfer orchestration saga with idempotency | [README](services/transaction-service/README.md) |
| **notification-service** | 3000 | Node/TS Kafka consumer → mock notifications, DLQ | [README](services/notification-service/README.md) |
| **frontend** | 5173 | React SPA, OAuth2 PKCE via `oidc-client-ts` | [README](frontend/README.md) |

## OAuth2 flows

### Authorization Code + PKCE

```mermaid
sequenceDiagram
  participant U as User (SPA)
  participant A as auth-service
  U->>A: GET /oauth2/authorize (response_type=code, code_challenge)
  A-->>U: login page
  U->>A: POST /login (credentials)
  A-->>U: 302 redirect_uri?code=AUTH_CODE
  U->>A: POST /oauth2/token (code, code_verifier)
  A->>A: verify code_verifier vs code_challenge (PKCE)
  A-->>U: access_token (RS256 JWT) + refresh_token
```

### Refresh-token rotation

```mermaid
sequenceDiagram
  participant C as Client
  participant A as auth-service
  C->>A: POST /oauth2/token (grant_type=refresh_token, RT1)
  A->>A: validate RT1 (hashed, unused), then rotate
  A-->>C: new access_token + RT2
  Note over A: RT1 is now consumed (single-use); RT2 is active in the same token family
```

### Refresh-token theft detection

```mermaid
sequenceDiagram
  participant L as Legit client
  participant T as Attacker (stole RT2)
  participant A as auth-service
  L->>A: refresh RT2 → RT3 (RT2 consumed)
  T->>A: refresh with stolen RT2 (already consumed!)
  A->>A: reuse of a consumed token = theft → revoke entire family
  A-->>T: 400 invalid_grant
  L->>A: next refresh (RT3) now fails → user must re-authenticate
```

## Screenshots

> _Placeholder._ Add SPA screenshots / a demo GIF here.

| View | Asset |
|------|-------|
| Login (PKCE) | `docs/img/login.png` |
| Wallet dashboard | `docs/img/wallet.png` |
| Transfer | `docs/img/transfer.png` |

## Testing strategy

- **Unit** — service-layer behavior with JUnit 5 + Mockito (Java) and Jest / Vitest (Node, frontend).
  Behavior, not getters/setters.
- **Integration** — Testcontainers spins up **real MongoDB + Kafka**; cross-service HTTP is stubbed
  with **WireMock** (e.g. the transaction → auth recipient lookup, including the `+`-in-email
  regression test). Requires Docker.
- **End-to-end** — verified live on a kind cluster: gateway → register → PKCE login → deposit →
  transfer, with balances settling across services via the saga.
- **Coverage** — JaCoCo report per Java service (`mvn verify`), uploaded as a CI artifact.

```bash
./mvnw verify                              # all Java services: unit + integration + coverage
cd services/notification-service && npm test
cd frontend && npm test
```

## CI/CD

GitHub Actions workflows in [`.github/workflows/`](.github/workflows):

| Workflow | Trigger | What it does |
|----------|---------|--------------|
| **ci.yml** | PR + push to main | Path-filtered builds (`dorny/paths-filter`); per changed service: `mvn verify` + JaCoCo artifact or `npm ci`/`test`/`lint` (+`build` for frontend); Trivy filesystem scan; Semgrep SAST (OWASP + Java) |
| **build-and-push.yml** | push to main, tag `v*.*.*` | Build all images → push to `ghcr.io/<owner>/securebank-<service>` (SHA/branch/semver tags) → Trivy image scan (fails on HIGH/CRITICAL) → cosign keyless signing (OIDC) |
| **helm-publish.yml** | tag `v*.*.*` | Lint + package the umbrella chart → publish to GitHub Pages Helm repo (`helm/chart-releaser-action`) |
| **deploy-staging.yml** | manual dispatch | GitOps pattern: bump the image tag in `gitops/staging/values.yaml` and open a PR (no direct cluster access) |

Images are non-root and signed; supply-chain scanning runs on both source and images. See
[`docs/SECURITY.md`](docs/SECURITY.md) for the threat model.

## Architecture decisions

Short ADRs in [`docs/ADRs/`](docs/ADRs):

1. [Custom auth server instead of Keycloak](docs/ADRs/ADR-001-custom-auth-server.md)
2. [Refresh-token rotation with family theft detection](docs/ADRs/ADR-002-refresh-token-rotation.md)
3. [MongoDB over PostgreSQL for the auth domain](docs/ADRs/ADR-003-mongodb-over-postgres.md)
4. [Orchestration-style saga for transfers](docs/ADRs/ADR-004-saga-transfers.md)

## Known limitations & future work

Being honest about what this is and isn't:

- **Not security-audited.** Sound patterns, but don't ship the auth server as-is. Dev defaults
  (`AUTH_MASTER_KEY`, seeded credentials) are clearly marked dev-only.
- **No account lockout / progressive backoff.** Gateway rate limiting + Argon2id are in place;
  per-account lockout, CAPTCHA, and MFA are future work.
- **Observability is partial.** Prometheus metrics (`/actuator/prometheus`) and structured JSON logs
  are wired; **distributed tracing (OpenTelemetry) is not yet** connected end to end.
- **Eventual consistency on transfers.** A freshly initiated transfer reads as `PENDING` until the
  saga settles ([ADR-004](docs/ADRs/ADR-004-saga-transfers.md)); compensation logic is minimal.
- **Local infra is single-node and ephemeral.** The bundled Helm `infra` subchart (Mongo/Kafka/Redis)
  uses `emptyDir` — for the demo only; production would use managed/HA datastores.
- **Refresh rotation can false-positive** on concurrent refreshes; mitigated by the SPA's single
  silent-renew coordinator, but a grace window would harden it.
- **Tests need Docker.** Testcontainers integration tests can't run where Docker isn't available; unit
  tests and `npm run test:unit` do.
- **CI not executed in this environment.** Workflows are authored and YAML-validated; they run on
  GitHub's hosted runners.

## License

[MIT](LICENSE) © Zohaib Hassan
