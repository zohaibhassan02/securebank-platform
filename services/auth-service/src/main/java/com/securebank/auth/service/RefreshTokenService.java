package com.securebank.auth.service;

import com.securebank.auth.domain.AuthEventType;
import com.securebank.auth.domain.RefreshToken;
import com.securebank.auth.repository.OAuth2ClientRepository;
import com.securebank.auth.repository.RefreshTokenRepository;
import com.securebank.auth.repository.UserRepository;
import com.securebank.auth.security.OAuth2AuthorizationDocumentRepository;
import com.securebank.auth.security.RefreshTokenLedger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Security ledger for refresh tokens, providing single-use rotation with family-based theft
 * detection on top of Spring Authorization Server.
 *
 * <p>Every issued refresh token is recorded (hashed) under a {@code familyId} equal to the SAS
 * authorization id, which is stable across the rotation chain. On rotation the predecessor is marked
 * {@code used}. Presenting an already-{@code used} (or {@code revoked}) token is treated as theft:
 * the whole family is revoked, the live authorization is removed, a {@code SUSPICIOUS_ACTIVITY} event
 * is published, and the request is rejected with {@code invalid_grant}.
 */
@Service
public class RefreshTokenService implements RefreshTokenLedger {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    /** OAuth2 error code raised on refresh-token reuse; mapped to HTTP 401 at the token endpoint. */
    public static final String REUSE_ERROR_CODE = "refresh_token_reuse";

    private final RefreshTokenRepository refreshTokens;
    private final OAuth2AuthorizationDocumentRepository authorizations;
    private final UserRepository users;
    private final OAuth2ClientRepository clients;
    private final AuthEventService authEvents;

    public RefreshTokenService(RefreshTokenRepository refreshTokens,
                               OAuth2AuthorizationDocumentRepository authorizations,
                               UserRepository users,
                               OAuth2ClientRepository clients,
                               AuthEventService authEvents) {
        this.refreshTokens = refreshTokens;
        this.authorizations = authorizations;
        this.users = users;
        this.clients = clients;
        this.authEvents = authEvents;
    }

    @Override
    public void recordIssuance(OAuth2Authorization authorization) {
        OAuth2Authorization.Token<OAuth2RefreshToken> token = authorization.getRefreshToken();
        if (token == null) {
            return;
        }
        String tokenHash = sha256(token.getToken().getTokenValue());
        if (refreshTokens.findByTokenHash(tokenHash).isPresent()) {
            return; // already recorded — save() can be called repeatedly for the same authorization
        }

        String familyId = authorization.getId();
        // Rotation: invalidate any still-active predecessor in this family.
        for (RefreshToken existing : refreshTokens.findByFamilyId(familyId)) {
            if (!existing.used() && !existing.revoked() && !existing.tokenHash().equals(tokenHash)) {
                refreshTokens.save(existing.withUsed(true));
            }
        }

        RefreshToken record = new RefreshToken(
                null,
                resolveUserId(authorization.getPrincipalName()),
                resolveClientId(authorization.getRegisteredClientId()),
                tokenHash,
                familyId,
                token.getToken().getIssuedAt(),
                token.getToken().getExpiresAt(),
                false,
                false);
        refreshTokens.save(record);
    }

    /**
     * Called before SAS validates a presented refresh token. Throws {@code invalid_grant} and
     * revokes the family if the token has already been used or the family is revoked (theft).
     */
    public void verifyNotReplayed(String rawRefreshToken) {
        String tokenHash = sha256(rawRefreshToken);
        refreshTokens.findByTokenHash(tokenHash).ifPresent(token -> {
            if (token.used() || token.revoked()) {
                log.warn("Detected reuse of refresh token in family {} — revoking family", token.familyId());
                revokeFamily(token.familyId());
                authEvents.record(AuthEventType.SUSPICIOUS_ACTIVITY, token.userId(), token.clientId(),
                        Map.of("reason", "refresh_token_reuse", "familyId", token.familyId()));
                throw new OAuth2AuthenticationException(new OAuth2Error(
                        REUSE_ERROR_CODE,
                        "Refresh token has already been used; the token family has been revoked",
                        null));
            }
        });
    }

    /**
     * Mark every token in the family revoked and remove the live authorization so its current
     * access/refresh tokens stop working immediately.
     */
    public void revokeFamily(String familyId) {
        List<RefreshToken> family = refreshTokens.findByFamilyId(familyId);
        for (RefreshToken token : family) {
            if (!token.revoked()) {
                refreshTokens.save(token.withRevoked(true));
            }
        }
        authorizations.deleteById(familyId);
    }

    private String resolveUserId(String principalName) {
        return users.findByEmail(principalName)
                .map(user -> user.id().toHexString())
                .orElse(principalName);
    }

    private String resolveClientId(String registeredClientId) {
        return clients.findById(registeredClientId)
                .map(com.securebank.auth.domain.OAuth2Client::clientId)
                .orElse(registeredClientId);
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
