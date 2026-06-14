package com.securebank.auth.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtTokenCustomizerTest {

    private final JwkKeyService jwkKeyService = mock(JwkKeyService.class);
    private final OAuth2TokenCustomizer<JwtEncodingContext> customizer =
            new TokenCustomizerConfig().jwtTokenCustomizer(jwkKeyService);

    @Test
    void stampsActiveKidAndAddsRolesAndEmailForUserAccessTokens() {
        when(jwkKeyService.activeKid()).thenReturn("active-kid-1");

        JwsHeader.Builder headers = JwsHeader.with(SignatureAlgorithm.RS256);
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder().subject("user@example.com");
        JwtEncodingContext context = accessTokenContext(headers, claims,
                new TestingAuthenticationToken("user@example.com", "n/a", "ROLE_USER", "ROLE_ADMIN"),
                AuthorizationGrantType.AUTHORIZATION_CODE);

        customizer.customize(context);

        assertThat(headers.build().getKeyId()).isEqualTo("active-kid-1");
        JwtClaimsSet built = claims.build();
        assertThat((Object) built.getClaim("email")).isEqualTo("user@example.com");
        assertThat((java.util.Collection<String>) built.getClaim("roles"))
                .containsExactlyInAnyOrder("USER", "ADMIN");
    }

    @Test
    void doesNotAddEmailForClientCredentialsTokens() {
        when(jwkKeyService.activeKid()).thenReturn("active-kid-1");

        JwsHeader.Builder headers = JwsHeader.with(SignatureAlgorithm.RS256);
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder().subject("service-client");
        JwtEncodingContext context = accessTokenContext(headers, claims,
                new TestingAuthenticationToken("service-client", "n/a"),
                AuthorizationGrantType.CLIENT_CREDENTIALS);

        customizer.customize(context);

        assertThat(headers.build().getKeyId()).isEqualTo("active-kid-1");
        assertThat((Object) claims.build().getClaim("email")).isNull();
    }

    private JwtEncodingContext accessTokenContext(JwsHeader.Builder headers,
                                                  JwtClaimsSet.Builder claims,
                                                  org.springframework.security.core.Authentication principal,
                                                  AuthorizationGrantType grantType) {
        RegisteredClient registeredClient = RegisteredClient.withId("cid")
                .clientId("spa-client")
                .clientAuthenticationMethod(org.springframework.security.oauth2.core.ClientAuthenticationMethod.NONE)
                .authorizationGrantType(grantType)
                .redirectUri("https://app.example.com/callback")
                .scope("openid")
                .build();

        return JwtEncodingContext.with(headers, claims)
                .registeredClient(registeredClient)
                .principal(principal)
                .authorizationGrantType(grantType)
                .tokenType(OAuth2TokenType.ACCESS_TOKEN)
                .build();
    }
}
