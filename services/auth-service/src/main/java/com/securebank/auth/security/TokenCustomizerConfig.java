package com.securebank.auth.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Customizes issued JWTs:
 * <ul>
 *   <li>stamps the JWS {@code kid} with the active signing key so the encoder selects a single key
 *       (this is what makes signing-key rotation work while multiple verification keys are published);</li>
 *   <li>adds {@code roles} and (for user grants) {@code email} claims to access tokens.</li>
 * </ul>
 */
@Configuration
public class TokenCustomizerConfig {

    private static final String ROLE_PREFIX = "ROLE_";

    @Bean
    public OAuth2TokenCustomizer<JwtEncodingContext> jwtTokenCustomizer(JwkKeyService jwkKeyService) {
        return context -> {
            context.getJwsHeader().keyId(jwkKeyService.activeKid());

            if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
                Authentication principal = context.getPrincipal();

                Set<String> roles = principal.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .filter(authority -> authority.startsWith(ROLE_PREFIX))
                        .map(authority -> authority.substring(ROLE_PREFIX.length()))
                        .collect(Collectors.toSet());
                if (!roles.isEmpty()) {
                    context.getClaims().claim("roles", roles);
                }

                if (!AuthorizationGrantType.CLIENT_CREDENTIALS.equals(context.getAuthorizationGrantType())) {
                    context.getClaims().claim("email", principal.getName());
                }
            }
        };
    }
}
