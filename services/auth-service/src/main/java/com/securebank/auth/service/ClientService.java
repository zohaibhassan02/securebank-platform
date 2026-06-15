package com.securebank.auth.service;

import com.securebank.auth.config.AuthProperties;
import com.securebank.auth.domain.OAuth2Client;
import com.securebank.auth.repository.OAuth2ClientRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;

/**
 * Admin registration of OAuth2 clients. Confidential clients are issued a one-time plaintext secret
 * (only its Argon2 hash is stored); public clients (PKCE) carry no secret.
 */
@Service
public class ClientService {

    private final OAuth2ClientRepository clients;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties properties;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public ClientService(OAuth2ClientRepository clients,
                         PasswordEncoder passwordEncoder,
                         AuthProperties properties,
                         Clock clock) {
        this.clients = clients;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    public RegisteredClientResult register(RegisterCommand command) {
        String clientId = (command.clientId() != null && !command.clientId().isBlank())
                ? command.clientId().trim()
                : "client-" + UUID.randomUUID();

        if (clients.existsByClientId(clientId)) {
            throw new DuplicateClientException(clientId);
        }

        String plaintextSecret = null;
        String secretHash = null;
        if (!command.publicClient()) {
            plaintextSecret = generateSecret();
            secretHash = passwordEncoder.encode(plaintextSecret);
        }

        Duration accessTtl = command.accessTokenTtl() != null ? command.accessTokenTtl() : properties.accessTokenTtl();
        Duration refreshTtl = command.refreshTokenTtl() != null ? command.refreshTokenTtl() : properties.refreshTokenTtl();

        OAuth2Client client = new OAuth2Client(
                null,
                clientId,
                secretHash,
                Set.copyOf(command.allowedGrantTypes()),
                Set.copyOf(command.allowedScopes()),
                command.redirectUris() == null ? Set.of() : Set.copyOf(command.redirectUris()),
                command.postLogoutRedirectUris() == null ? Set.of() : Set.copyOf(command.postLogoutRedirectUris()),
                accessTtl,
                refreshTtl,
                Instant.now(clock));

        OAuth2Client saved = clients.save(client);
        return new RegisteredClientResult(saved.id(), saved.clientId(), plaintextSecret, saved.isPublicClient());
    }

    private String generateSecret() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * @param publicClient when true, a PKCE public client with no secret is created
     */
    public record RegisterCommand(
            String clientId,
            boolean publicClient,
            Set<String> allowedGrantTypes,
            Set<String> allowedScopes,
            Set<String> redirectUris,
            Set<String> postLogoutRedirectUris,
            Duration accessTokenTtl,
            Duration refreshTokenTtl
    ) {
    }

    /**
     * @param clientSecret the plaintext secret, returned only at creation time (null for public clients)
     */
    public record RegisteredClientResult(
            String id,
            String clientId,
            String clientSecret,
            boolean publicClient
    ) {
    }

    public static class DuplicateClientException extends RuntimeException {
        public DuplicateClientException(String clientId) {
            super("A client with id '" + clientId + "' already exists");
        }
    }
}
