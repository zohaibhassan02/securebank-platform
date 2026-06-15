# Security — threat model (lite)

A focused threat model for an authentication-centric banking platform. For each of the top threats we
list the attack and the **mitigation as actually implemented in this repo**, plus honest gaps.

> This is a portfolio project. The design follows sound patterns, but it has **not** had a
> professional security audit and should not be treated as production-ready. See
> [Known limitations](../README.md#known-limitations--future-work).

## Assets & trust boundaries

- **Assets:** user credentials, access/refresh tokens, signing keys, wallet balances, transfer
  integrity, the audit trail.
- **Boundaries:** browser ↔ gateway (public), gateway ↔ internal services, services ↔ MongoDB/Kafka/
  Redis. Only the gateway is intended to be public.

## Top 8 threats and mitigations

### 1. Token theft (access / refresh token exfiltration)
- **Risk:** a stolen token impersonates the user.
- **Mitigations:** access tokens are short-lived (15 min) RS256 JWTs; refresh tokens are **hashed at
  rest, single-use and rotated**, with **family-based reuse detection** that revokes the whole family
  on replay ([ADR-002](ADRs/ADR-002-refresh-token-rotation.md)). The SPA is a public PKCE client
  and stores tokens in memory via `oidc-client-ts` with silent renew.
- **Gaps:** no token binding / DPoP; browser-side storage is still XSS-exposed in principle.

### 2. Replay attacks
- **Risk:** capturing and re-sending a valid request/token.
- **Mitigations:** short token TTL bounds the replay window; refresh tokens are single-use (a replayed
  refresh is detected as reuse); transfers carry an **`Idempotency-Key`** so a replayed transfer
  returns the original result instead of double-spending.
- **Gaps:** no per-request nonce on resource APIs; rely on TLS + short TTLs.

### 3. CSRF (cross-site request forgery)
- **Risk:** a malicious site triggers authenticated state-changing requests.
- **Mitigations:** resource APIs are **stateless and Bearer-token authenticated** — no ambient cookie
  credentials to ride, which structurally defeats classic CSRF. CORS is an explicit allowlist (no
  wildcards). The auth-server's session-based `/login` is CSRF-relevant and handled by Spring Security.
- **Gaps:** if cookies were ever introduced for APIs, CSRF tokens would be required.

### 4. Brute force / credential stuffing
- **Risk:** automated guessing of passwords or tokens.
- **Mitigations:** **Redis-backed rate limiting at the gateway**, tighter on auth endpoints
  (register/token) than general traffic; **Argon2id** password hashing makes offline cracking of any
  leaked hash expensive.
- **Gaps:** **no account lockout / progressive delays** and no CAPTCHA yet — noted as future work.

### 5. Account enumeration
- **Risk:** distinguishing "user exists" from "doesn't" via responses/timing.
- **Mitigations:** authentication failures return generic errors; the recipient `lookup` used by
  transfers requires a valid Bearer token (not anonymous). RFC 7807 problem responses are uniform.
- **Gaps:** registration reveals "email already registered" by design (UX trade-off); timing
  side-channels are not specifically equalized.

### 6. JWT confusion / token forgery
- **Risk:** `alg=none`, algorithm substitution (RS→HS key confusion), or accepting tokens from the
  wrong issuer.
- **Mitigations:** tokens are **RS256** and validated against the auth-server **JWKS**; resource
  servers (gateway, wallet, transaction) are configured with the JWKS/issuer and Spring Security's
  validators reject `none` and mismatched `iss`/signature. Signing keys are asymmetric — services hold
  only the **public** key.
- **Gaps:** key rotation is supported via JWKS but there is no automated rotation schedule.

### 7. IDOR (insecure direct object reference)
- **Risk:** accessing another user's wallet/transfer by changing an id.
- **Mitigations:** wallet and "my transactions" endpoints derive identity from the **JWT subject**
  (`/me`), not from a client-supplied id — there is no id to tamper with. Transfers are scoped to the
  authenticated initiator.
- **Gaps:** admin endpoints rely on `ROLE_ADMIN`; fine-grained per-object authorization beyond owner
  checks is minimal.

### 8. Insecure deserialization
- **Risk:** untrusted input deserialized into exploitable object graphs.
- **Mitigations:** all external input is **JSON bound to immutable Java records / Zod schemas**, not
  native Java/Node deserialization. Kafka payloads in notification-service are **Zod-validated**, and
  invalid messages are dead-lettered rather than processed. No use of `ObjectInputStream` or
  polymorphic type handling.
- **Gaps:** dependency-level deserialization CVEs are covered only by Trivy/Dependabot-style scanning,
  not custom controls.

## Supporting controls

- **Audit:** every authentication event is emitted to `auth.events` (tamper-evident trail lives off
  the auth DB).
- **Transport:** TLS assumed at the ingress in any real deployment (terminated at the gateway/ingress).
- **Secrets:** no secrets in code; `.env` locally, Kubernetes Secrets in-cluster; dev defaults are
  clearly marked dev-only.
- **Supply chain:** CI runs Trivy (fs + image) and Semgrep (OWASP + Java); images are signed with
  cosign (keyless OIDC). See [CI/CD](../README.md#cicd).
- **Containers:** non-root UID, dropped capabilities, read-only-friendly images.

## Reporting

This is a demonstration repository. For a real project, a `SECURITY.md` here would carry a private
disclosure contact and an SLA.
