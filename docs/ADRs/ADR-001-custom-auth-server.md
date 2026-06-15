# ADR-001: Build a custom authorization server instead of using Keycloak

- **Status:** Accepted
- **Date:** 2025
- **Context tags:** auth, scope

## Context

The platform needs an OAuth2/OIDC provider: authorization-code + PKCE for the SPA, RS256 JWTs with a
JWKS endpoint, refresh-token rotation, and user/client management. The obvious off-the-shelf option
is Keycloak (or Auth0/Okta).

This is, however, a **portfolio project whose headline is the authentication service**. The goal is
to demonstrate first-hand command of the OAuth2/OIDC machinery — token issuance, key rotation,
refresh-token theft detection, PKCE — not to integrate a black box that already hides all of it.

## Decision

Build the authorization server on **Spring Authorization Server 1.3** inside `auth-service`, owning:

- the authorization, token, JWKS, revocation and OIDC-discovery endpoints;
- user storage (MongoDB) with Argon2id password hashing;
- OAuth client registration;
- refresh-token rotation and family-based theft detection ([ADR-002](ADR-002-refresh-token-rotation.md));
- audit events to Kafka `auth.events`.

Spring Authorization Server (not a from-absolute-scratch implementation) gives spec-correct
primitives while still leaving the interesting policy in our code.

## Consequences

**Positive**
- Demonstrates real understanding of the protocol; the security-critical logic is reviewable in-repo.
- No external IdP to run/operate for local dev or in the kind demo.
- Full control over token claims, TTLs, rotation semantics and audit.

**Negative / trade-offs**
- We own security-sensitive code that Keycloak would have hardened for us — acceptable for a portfolio,
  **not** a recommendation for production without a security review.
- Missing the breadth Keycloak ships (social login, SCIM, admin UI, MFA, brute-force lockout out of
  the box). Some of these are noted as future work.

## When this would be the wrong call

For a real product, prefer a managed IdP or Keycloak unless authentication *is* the product. The
custom build here is justified by the project's explicit purpose.
