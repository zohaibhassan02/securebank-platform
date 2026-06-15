package com.securebank.auth.web.dto;

import jakarta.validation.constraints.NotEmpty;

import java.time.Duration;
import java.util.Set;

/**
 * Admin request to register an OAuth2 client.
 *
 * @param publicClient when true a PKCE public client (no secret) is created
 */
public record CreateClientRequest(
        String clientId,
        boolean publicClient,
        @NotEmpty Set<String> allowedGrantTypes,
        Set<String> allowedScopes,
        Set<String> redirectUris,
        Set<String> postLogoutRedirectUris,
        Duration accessTokenTtl,
        Duration refreshTokenTtl
) {
}
