# auth-service

The headline component: a **custom OAuth2 / OpenID Connect authorization server** built on Spring
Authorization Server. Issues RS256-signed JWTs, manages users and OAuth clients, and audits every
authentication event to Kafka.

- **Port:** `9000`
- **Stack:** Spring Boot 3.3, Spring Authorization Server 1.3, Spring Security 6, MongoDB, Kafka
- **Persistence:** MongoDB (`auth_db`) — users, OAuth clients, refresh-token families
- **Events:** publishes to `auth.events`

## Security model

| Concern | Implementation |
|---------|----------------|
| Password hashing | Argon2id (`Argon2PasswordEncoder`) |
| Access tokens | RS256 JWT, 15-minute TTL, JWKS-published signing key |
| Refresh tokens | Stored hashed, single-use, **rotated** on each use, **family-tracked** for theft detection |
| Public clients | PKCE required (no client secret) |
| Audit | Every login / token / failure event emitted to `auth.events` |

See [ADR-002](../../docs/ADRs/ADR-002-refresh-token-rotation.md) for the rotation/theft-detection design
and [ADR-001](../../docs/ADRs/ADR-001-custom-auth-server.md) for why this is custom rather than Keycloak.

## Endpoints

### OAuth2 / OIDC (Spring Authorization Server)
| Method | Path | Purpose |
|--------|------|---------|
| GET | `/.well-known/openid-configuration` | OIDC discovery document |
| GET | `/oauth2/jwks` | JSON Web Key Set (public signing keys) |
| GET | `/oauth2/authorize` | Authorization endpoint (Auth Code + PKCE) |
| POST | `/oauth2/token` | Token endpoint (code exchange, refresh) |
| POST | `/oauth2/revoke` | Token revocation |
| GET/POST | `/login` | Form login (session for the authorize step) |

### User API (`/api/v1/users`)
| Method | Path | Auth | Purpose |
|--------|------|------|---------|
| POST | `/register` | public | Register a new user |
| GET | `/me` | Bearer | Current user profile |
| GET | `/lookup?email=` | Bearer | Resolve a user by email (used by transaction-service) |
| POST | `/me/change-password` | Bearer | Change password |

### Admin API (`/api/v1/admin`, `ROLE_ADMIN`)
| Method | Path | Purpose |
|--------|------|---------|
| GET | `/users` | List users |
| POST | `/clients` | Register an OAuth2 client |

## Environment variables

| Variable | Default (docker profile) | Description |
|----------|--------------------------|-------------|
| `MONGODB_URI` | `mongodb://mongo:27017/auth_db` | MongoDB connection |
| `KAFKA_BOOTSTRAP_SERVERS` | `kafka:9092` | Kafka brokers |
| `AUTH_ISSUER` | `http://auth-service:9000` | OIDC issuer / token `iss` |
| `AUTH_MASTER_KEY` | _(empty — required)_ | Base64 32-byte key for encrypting client secrets at rest |
| `AUTH_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | CORS allowlist (no wildcards) |
| `SECUREBANK_BOOTSTRAP_SEED` | `false` | When `true`, seeds a demo admin/user + the SPA client (dev/kind only) |

> `AUTH_MASTER_KEY` and the seeded credentials are **dev-only** defaults. Never reuse them outside
> local development.

## Run locally

```bash
# from repo root — starts mongo + kafka + redis
docker compose up -d

# run with the local profile (points at the compose infra, seeds demo data)
./mvnw spring-boot:run -pl services/auth-service -Dspring-boot.run.profiles=local
```

Seeded by the `local` profile: admin `admin@securebank.local` / `admin-password-123`, demo user
`demo@securebank.local` / `demo-password-123`, and the `securebank-spa` public PKCE client.

## Run tests

```bash
./mvnw -pl services/auth-service test       # unit tests
./mvnw -pl services/auth-service verify      # + Testcontainers integration tests (needs Docker)
```
