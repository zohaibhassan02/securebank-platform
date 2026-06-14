package com.securebank.auth.security;

import com.securebank.auth.service.RefreshTokenService;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2RefreshTokenAuthenticationToken;

/**
 * Decorates Spring Authorization Server's refresh-token provider with single-use enforcement.
 *
 * <p>Before delegating, it asks the {@link RefreshTokenService} whether the presented token has
 * already been used (or its family revoked); if so the call is rejected and the family is revoked.
 * Otherwise the standard provider runs and rotation is recorded when the new authorization is saved.
 */
public class RotatingRefreshTokenAuthenticationProvider implements AuthenticationProvider {

    private final AuthenticationProvider delegate;
    private final RefreshTokenService refreshTokenService;

    public RotatingRefreshTokenAuthenticationProvider(AuthenticationProvider delegate,
                                                      RefreshTokenService refreshTokenService) {
        this.delegate = delegate;
        this.refreshTokenService = refreshTokenService;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        OAuth2RefreshTokenAuthenticationToken token = (OAuth2RefreshTokenAuthenticationToken) authentication;
        refreshTokenService.verifyNotReplayed(token.getRefreshToken());
        return delegate.authenticate(authentication);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return OAuth2RefreshTokenAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
