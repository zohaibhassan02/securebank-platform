package com.securebank.auth.config;

import com.securebank.auth.domain.User;
import com.securebank.auth.repository.OAuth2ClientRepository;
import com.securebank.auth.repository.UserRepository;
import com.securebank.auth.service.ClientService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * Local-profile seed data so the React SPA works out of the box: registers the SPA public (PKCE)
 * client plus a demo admin and a demo user. Idempotent — safe to run on every startup.
 *
 * <p>DEV ONLY. The seeded passwords are throwaway. The seeder is gated on
 * {@code securebank.bootstrap.seed=true} — enabled by the {@code local} profile for dev, and by the
 * {@code values-local} Helm overlay for the kind demo. It stays off in plain {@code docker}/default
 * and in production.
 */
@Configuration
@ConditionalOnProperty(prefix = "securebank.bootstrap", name = "seed", havingValue = "true")
public class LocalBootstrapSeeder {

    private static final Logger log = LoggerFactory.getLogger(LocalBootstrapSeeder.class);

    public static final String SPA_CLIENT_ID = "securebank-spa";
    public static final String SPA_REDIRECT_URI = "http://localhost:5173/callback";
    // Where the IdP returns the browser after RP-initiated logout (OIDC end-session).
    public static final String SPA_POST_LOGOUT_REDIRECT_URI = "http://localhost:5173/";

    @Bean
    public ApplicationRunner seedLocalData(UserRepository users,
                                           PasswordEncoder passwordEncoder,
                                           OAuth2ClientRepository clients,
                                           ClientService clientService,
                                           Clock clock) {
        return args -> {
            ensureUser(users, passwordEncoder, clock, "admin@securebank.local", "admin-password-123",
                    Set.of("USER", "ADMIN"));
            ensureUser(users, passwordEncoder, clock, "demo@securebank.local", "demo-password-123",
                    Set.of("USER"));

            if (!clients.existsByClientId(SPA_CLIENT_ID)) {
                clientService.register(new ClientService.RegisterCommand(
                        SPA_CLIENT_ID,
                        true, // public client — PKCE, no secret
                        Set.of("authorization_code", "refresh_token"),
                        Set.of("openid", "profile"),
                        Set.of(SPA_REDIRECT_URI),
                        Set.of(SPA_POST_LOGOUT_REDIRECT_URI),
                        Duration.ofMinutes(15),
                        Duration.ofDays(7)));
                log.info("Seeded SPA public client '{}' with redirect URI {}", SPA_CLIENT_ID, SPA_REDIRECT_URI);
            }
        };
    }

    private void ensureUser(UserRepository users, PasswordEncoder passwordEncoder, Clock clock,
                            String email, String rawPassword, Set<String> roles) {
        if (users.existsByEmail(email)) {
            return;
        }
        users.save(User.newUser(email, passwordEncoder.encode(rawPassword), roles, Instant.now(clock)));
        log.info("Seeded local user '{}' with roles {}", email, roles);
    }
}
