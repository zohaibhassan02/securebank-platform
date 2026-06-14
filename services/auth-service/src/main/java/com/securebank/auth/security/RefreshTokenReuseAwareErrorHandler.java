package com.securebank.auth.security;

import com.securebank.auth.service.RefreshTokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.http.converter.OAuth2ErrorHttpMessageConverter;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

import java.io.IOException;

/**
 * Token-endpoint failure handler that returns the RFC 6749 error body, choosing HTTP 401 for client
 * authentication failures and for our refresh-token-reuse (theft) signal, and HTTP 400 otherwise.
 */
class RefreshTokenReuseAwareErrorHandler implements AuthenticationFailureHandler {

    private final OAuth2ErrorHttpMessageConverter errorConverter = new OAuth2ErrorHttpMessageConverter();

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        OAuth2Error error = (exception instanceof OAuth2AuthenticationException oauthEx)
                ? oauthEx.getError()
                : new OAuth2Error(OAuth2ErrorCodes.INVALID_REQUEST);

        HttpStatus status = isUnauthorized(error.getErrorCode()) ? HttpStatus.UNAUTHORIZED : HttpStatus.BAD_REQUEST;
        response.setStatus(status.value());
        errorConverter.write(error, null, new ServletServerHttpResponse(response));
    }

    private boolean isUnauthorized(String errorCode) {
        return RefreshTokenService.REUSE_ERROR_CODE.equals(errorCode)
                || OAuth2ErrorCodes.INVALID_CLIENT.equals(errorCode);
    }
}
