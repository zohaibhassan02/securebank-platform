# ADR-002: Refresh-token rotation with family-based theft detection

- **Status:** Accepted
- **Date:** 2025
- **Context tags:** auth, security

## Context

Access tokens are short-lived (15 min) JWTs; refresh tokens are long-lived and therefore the more
valuable target. If a refresh token leaks (XSS, logs, a stolen backup), a static long-lived refresh
token lets an attacker mint access tokens indefinitely.

We need refresh tokens that are both usable for legitimate silent renewal **and** resilient to theft.

## Decision

Implement **single-use rotating refresh tokens with family tracking**:

1. **Hashed at rest.** Refresh tokens are stored only as hashes in MongoDB — a database leak does not
   expose usable tokens.
2. **Single-use + rotation.** Every successful refresh consumes the presented token and issues a new
   one. The old token is immediately invalid.
3. **Family lineage.** All tokens descended from one login share a *family id*. Rotation records the
   chain.
4. **Theft detection by reuse.** If an *already-consumed* token from a family is presented again, that
   is the signature of theft (the legitimate client and the attacker both hold a copy and both try to
   rotate). The server **revokes the entire family**, forcing re-authentication.

This is the standard OAuth refresh-token-rotation / "reuse detection" pattern (RFC 6819 §5.2.2.3).

## Consequences

**Positive**
- A leaked refresh token has a narrow window: the next legitimate rotation invalidates the attacker's
  copy, and the reuse trips family revocation.
- Stored hashes mean the persistence layer never holds replayable secrets.

**Negative / trade-offs**
- Rotation makes refresh **stateful** — the server must persist and look up token families (a pure
  stateless JWT-only design can't do reuse detection).
- A legitimate client that races two refreshes (e.g. two tabs) can trigger a false-positive family
  revocation. Mitigated by the SPA's single silent-renew coordinator; a small grace window is possible
  future work.

## Verification

Covered by unit tests around the refresh service and the auth-flow integration test (reuse of a
consumed token revokes the family).
