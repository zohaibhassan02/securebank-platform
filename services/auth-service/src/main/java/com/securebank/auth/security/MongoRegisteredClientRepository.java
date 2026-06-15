package com.securebank.auth.security;

import com.securebank.auth.config.AuthProperties;
import com.securebank.auth.domain.OAuth2Client;
import com.securebank.auth.repository.OAuth2ClientRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.OAuth2TokenFormat;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * Spring Authorization Server client registry backed by the {@link OAuth2Client} Mongo collection.
 *
 * <p>Public clients (no stored secret) require PKCE; confidential clients authenticate with a
 * client secret matched against the stored Argon2 hash via the shared {@code PasswordEncoder}.
 * Refresh-token reuse is disabled so SAS rotates the refresh token on every exchange.
 */
@Service
public class MongoRegisteredClientRepository implements RegisteredClientRepository {

    private final OAuth2ClientRepository clients;
    private final AuthProperties properties;
    private final java.time.Clock clock;

    public MongoRegisteredClientRepository(OAuth2ClientRepository clients,
                                           AuthProperties properties,
                                           java.time.Clock clock) {
        this.clients = clients;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void save(RegisteredClient registeredClient) {
        Assert.notNull(registeredClient, "registeredClient cannot be null");
        clients.save(toDomain(registeredClient));
    }

    @Override
    public RegisteredClient findById(String id) {
        return clients.findById(id).map(this::toRegisteredClient).orElse(null);
    }

    @Override
    public RegisteredClient findByClientId(String clientId) {
        return clients.findByClientId(clientId).map(this::toRegisteredClient).orElse(null);
    }

    private RegisteredClient toRegisteredClient(OAuth2Client client) {
        RegisteredClient.Builder builder = RegisteredClient.withId(client.id())
                .clientId(client.clientId())
                .clientIdIssuedAt(client.createdAt());

        if (client.isPublicClient()) {
            builder.clientAuthenticationMethod(ClientAuthenticationMethod.NONE);
        } else {
            builder.clientSecret(client.clientSecretHash())
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST);
        }

        client.allowedGrantTypes().forEach(grant ->
                builder.authorizationGrantType(new AuthorizationGrantType(grant)));
        client.redirectUris().forEach(builder::redirectUri);
        if (client.postLogoutRedirectUris() != null) {
            client.postLogoutRedirectUris().forEach(builder::postLogoutRedirectUri);
        }
        client.allowedScopes().forEach(builder::scope);

        Duration accessTtl = client.accessTokenTtl() != null ? client.accessTokenTtl() : properties.accessTokenTtl();
        Duration refreshTtl = client.refreshTokenTtl() != null ? client.refreshTokenTtl() : properties.refreshTokenTtl();

        return builder
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(client.isPublicClient())
                        .requireAuthorizationConsent(false)
                        .build())
                .tokenSettings(TokenSettings.builder()
                        .accessTokenFormat(OAuth2TokenFormat.SELF_CONTAINED)
                        .accessTokenTimeToLive(accessTtl)
                        .refreshTokenTimeToLive(refreshTtl)
                        .reuseRefreshTokens(false)
                        .idTokenSignatureAlgorithm(SignatureAlgorithm.RS256)
                        .build())
                .build();
    }

    private OAuth2Client toDomain(RegisteredClient rc) {
        Set<String> grants = rc.getAuthorizationGrantTypes().stream()
                .map(AuthorizationGrantType::getValue).collect(java.util.stream.Collectors.toSet());
        boolean isPublic = rc.getClientAuthenticationMethods().contains(ClientAuthenticationMethod.NONE);

        return new OAuth2Client(
                rc.getId(),
                rc.getClientId(),
                isPublic ? null : rc.getClientSecret(),
                grants,
                Set.copyOf(rc.getScopes()),
                Set.copyOf(rc.getRedirectUris()),
                Set.copyOf(rc.getPostLogoutRedirectUris()),
                rc.getTokenSettings().getAccessTokenTimeToLive(),
                rc.getTokenSettings().getRefreshTokenTimeToLive(),
                rc.getClientIdIssuedAt() != null ? rc.getClientIdIssuedAt() : Instant.now(clock));
    }
}
