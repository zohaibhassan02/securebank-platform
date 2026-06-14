package com.securebank.auth.domain;

import java.time.Instant;

/**
 * A security ledger entry for a single issued refresh token.
 *
 * <p>The raw token value is never stored — only its SHA-256 hash. Tokens are rotated on every use:
 * the presented token is marked {@code used} and a successor is issued within the same
 * {@link #familyId()}. Presenting an already-{@code used} token signals theft and triggers
 * revocation of the entire family.
 */
public record RefreshToken(
        String id,
        String userId,
        String clientId,
        String tokenHash,
        String familyId,
        Instant issuedAt,
        Instant expiresAt,
        boolean used,
        boolean revoked
) {

    public RefreshToken withUsed(boolean isUsed) {
        return new RefreshToken(id, userId, clientId, tokenHash, familyId, issuedAt, expiresAt, isUsed, revoked);
    }

    public RefreshToken withRevoked(boolean isRevoked) {
        return new RefreshToken(id, userId, clientId, tokenHash, familyId, issuedAt, expiresAt, used, isRevoked);
    }

    public boolean isActive(Instant now) {
        return !used && !revoked && expiresAt.isAfter(now);
    }
}
