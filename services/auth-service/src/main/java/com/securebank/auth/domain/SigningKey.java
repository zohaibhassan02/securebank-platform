package com.securebank.auth.domain;

import java.time.Instant;

/**
 * An RSA signing key pair used to sign and verify RS256 JWTs.
 *
 * <p>The private key PEM is stored encrypted at rest (AES-256-GCM with the master key from the
 * environment); the public key PEM is stored in the clear and published via the JWK set endpoint.
 * Exactly one key is {@code active} (used for signing) at a time; recently rotated keys are retained
 * so tokens they signed remain verifiable until they expire.
 */
public record SigningKey(
        String id,
        String kid,
        String algorithm,
        String publicKeyPem,
        String privateKeyPem,
        Instant createdAt,
        boolean active
) {

    public SigningKey withActive(boolean isActive) {
        return new SigningKey(id, kid, algorithm, publicKeyPem, privateKeyPem, createdAt, isActive);
    }
}
