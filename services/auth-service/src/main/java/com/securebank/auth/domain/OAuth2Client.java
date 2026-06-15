package com.securebank.auth.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * An OAuth2 client registration.
 *
 * <p>Public clients (e.g. the React SPA) carry a {@code null} secret and rely on PKCE; confidential
 * clients store an Argon2 hash of their secret in {@link #clientSecretHash()}.
 */
public record OAuth2Client(
        String id,
        String clientId,
        String clientSecretHash,
        Set<String> allowedGrantTypes,
        Set<String> allowedScopes,
        Set<String> redirectUris,
        Set<String> postLogoutRedirectUris,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        Instant createdAt
) {
    public boolean isPublicClient() {
        return clientSecretHash == null || clientSecretHash.isBlank();
    }
}
