package com.securebank.auth.security;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.securebank.auth.config.AuthProperties;
import com.securebank.auth.service.RefreshTokenService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2RefreshTokenAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configurers.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

import java.util.List;

/**
 * Spring Authorization Server wiring: the protocol endpoints ({@code /oauth2/*}, {@code /userinfo},
 * {@code /.well-known/openid-configuration}) plus our refresh-token rotation hook.
 */
@Configuration
public class AuthorizationServerConfig {

    private final RefreshTokenService refreshTokenService;

    public AuthorizationServerConfig(RefreshTokenService refreshTokenService) {
        this.refreshTokenService = refreshTokenService;
    }

    @Bean
    @Order(1)
    public SecurityFilterChain authorizationServerSecurityFilterChain(HttpSecurity http) throws Exception {
        OAuth2AuthorizationServerConfiguration.applyDefaultSecurity(http);

        OAuth2AuthorizationServerConfigurer configurer =
                http.getConfigurer(OAuth2AuthorizationServerConfigurer.class);
        configurer
                .oidc(Customizer.withDefaults())
                .tokenEndpoint(tokenEndpoint -> tokenEndpoint
                        .authenticationProviders(this::wrapRefreshTokenProvider)
                        .errorResponseHandler(new RefreshTokenReuseAwareErrorHandler()));

        http
                // Allow the SPA to call token/userinfo/jwks/discovery cross-origin (allowlist from CorsConfig).
                .cors(Customizer.withDefaults())
                // Redirect browsers hitting /oauth2/authorize without a session to the login page.
                .exceptionHandling(exceptions -> exceptions
                        .defaultAuthenticationEntryPointFor(
                                new LoginUrlAuthenticationEntryPoint("/login"),
                                new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
                // Accept bearer JWTs at the OIDC userinfo endpoint.
                .oauth2ResourceServer(resourceServer -> resourceServer.jwt(Customizer.withDefaults()));

        return http.build();
    }

    /**
     * Replace the default refresh-token provider with our single-use / theft-detecting decorator.
     */
    private void wrapRefreshTokenProvider(List<AuthenticationProvider> providers) {
        for (int i = 0; i < providers.size(); i++) {
            if (providers.get(i) instanceof OAuth2RefreshTokenAuthenticationProvider defaultProvider) {
                providers.set(i, new RotatingRefreshTokenAuthenticationProvider(defaultProvider, refreshTokenService));
            }
        }
    }

    @Bean
    public AuthorizationServerSettings authorizationServerSettings(AuthProperties properties) {
        return AuthorizationServerSettings.builder()
                .issuer(properties.issuer())
                .build();
    }

    @Bean
    public JwtDecoder jwtDecoder(JWKSource<SecurityContext> jwkSource) {
        return OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkSource);
    }
}
