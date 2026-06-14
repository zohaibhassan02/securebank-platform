package com.securebank.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

/**
 * Externalized configuration for the auth service, bound from {@code securebank.auth.*}.
 *
 * @param issuer                 the OAuth2/OIDC issuer identifier (must match the public URL)
 * @param masterKey              base64-encoded 32-byte AES key used to encrypt signing-key private PEMs at rest
 * @param corsAllowedOrigins     explicit CORS allowlist (no wildcards)
 * @param maxFailedLoginAttempts consecutive failures before an account is locked
 * @param accessTokenTtl         access-token lifetime (default 15 minutes)
 * @param refreshTokenTtl        refresh-token lifetime (default 7 days)
 * @param keyRotation            signing-key rotation policy
 */
@ConfigurationProperties(prefix = "securebank.auth")
public record AuthProperties(
        @DefaultValue("http://localhost:9000") String issuer,
        String masterKey,
        @DefaultValue({}) List<String> corsAllowedOrigins,
        @DefaultValue("5") int maxFailedLoginAttempts,
        @DefaultValue("15m") Duration accessTokenTtl,
        @DefaultValue("7d") Duration refreshTokenTtl,
        @DefaultValue KeyRotation keyRotation
) {

    /**
     * @param interval  how often a fresh signing key is minted and made active
     * @param retention how long a rotated-out key is retained so tokens it signed remain verifiable
     */
    public record KeyRotation(
            @DefaultValue("PT24H") Duration interval,
            @DefaultValue("PT48H") Duration retention
    ) {
    }
}
