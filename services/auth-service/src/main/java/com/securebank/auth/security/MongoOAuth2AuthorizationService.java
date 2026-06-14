package com.securebank.auth.security;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.security.jackson2.SecurityJackson2Modules;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.jackson2.OAuth2AuthorizationServerJackson2Module;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * MongoDB-backed {@link OAuth2AuthorizationService}. Persists Spring Authorization Server's
 * authorization aggregate (authorization code + access/refresh/id tokens and their metadata) so
 * tokens survive restarts and introspection/revocation work across instances.
 *
 * <p>Structurally mirrors the upstream {@code JdbcOAuth2AuthorizationService}: complex maps are
 * serialized to JSON using the Spring Security Jackson modules. On every save it notifies the
 * {@link RefreshTokenLedger} so the rotation/theft-detection ledger stays in sync.
 */
@Service
public class MongoOAuth2AuthorizationService implements OAuth2AuthorizationService {

    private final OAuth2AuthorizationDocumentRepository documents;
    private final RegisteredClientRepository registeredClientRepository;
    private final RefreshTokenLedger refreshTokenLedger;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public MongoOAuth2AuthorizationService(OAuth2AuthorizationDocumentRepository documents,
                                           RegisteredClientRepository registeredClientRepository,
                                           RefreshTokenLedger refreshTokenLedger) {
        this.documents = documents;
        this.registeredClientRepository = registeredClientRepository;
        this.refreshTokenLedger = refreshTokenLedger;

        ClassLoader classLoader = MongoOAuth2AuthorizationService.class.getClassLoader();
        List<Module> securityModules = SecurityJackson2Modules.getModules(classLoader);
        this.objectMapper.registerModules(securityModules);
        this.objectMapper.registerModule(new OAuth2AuthorizationServerJackson2Module());
    }

    @Override
    public void save(OAuth2Authorization authorization) {
        Assert.notNull(authorization, "authorization cannot be null");
        documents.save(toDocument(authorization));
        refreshTokenLedger.recordIssuance(authorization);
    }

    @Override
    public void remove(OAuth2Authorization authorization) {
        Assert.notNull(authorization, "authorization cannot be null");
        documents.deleteById(authorization.getId());
    }

    @Override
    public OAuth2Authorization findById(String id) {
        Assert.hasText(id, "id cannot be empty");
        return documents.findById(id).map(this::toObject).orElse(null);
    }

    @Override
    public OAuth2Authorization findByToken(String token, OAuth2TokenType tokenType) {
        Assert.hasText(token, "token cannot be empty");
        java.util.Optional<OAuth2AuthorizationDocument> result;
        if (tokenType == null) {
            result = documents.findByAnyTokenValue(token);
        } else if (OAuth2ParameterNames.STATE.equals(tokenType.getValue())) {
            result = documents.findByState(token);
        } else if (OAuth2ParameterNames.CODE.equals(tokenType.getValue())) {
            result = documents.findByAuthorizationCodeValue(token);
        } else if (OAuth2TokenType.ACCESS_TOKEN.equals(tokenType)) {
            result = documents.findByAccessTokenValue(token);
        } else if (OAuth2TokenType.REFRESH_TOKEN.equals(tokenType)) {
            result = documents.findByRefreshTokenValue(token);
        } else if (OidcParameterNames.ID_TOKEN.equals(tokenType.getValue())) {
            result = documents.findByOidcIdTokenValue(token);
        } else {
            result = java.util.Optional.empty();
        }
        return result.map(this::toObject).orElse(null);
    }

    // ---- mapping: document -> OAuth2Authorization ----

    private OAuth2Authorization toObject(OAuth2AuthorizationDocument doc) {
        RegisteredClient registeredClient = registeredClientRepository.findById(doc.getRegisteredClientId());
        if (registeredClient == null) {
            throw new DataRetrievalFailureException(
                    "The RegisteredClient with id '" + doc.getRegisteredClientId() + "' was not found.");
        }

        OAuth2Authorization.Builder builder = OAuth2Authorization.withRegisteredClient(registeredClient)
                .id(doc.getId())
                .principalName(doc.getPrincipalName())
                .authorizationGrantType(resolveGrantType(doc.getAuthorizationGrantType()))
                .authorizedScopes(doc.getAuthorizedScopes() == null ? Set.of() : doc.getAuthorizedScopes())
                .attributes(attrs -> attrs.putAll(parseMap(doc.getAttributes())));

        if (doc.getState() != null) {
            builder.attribute(OAuth2ParameterNames.STATE, doc.getState());
        }

        if (doc.getAuthorizationCodeValue() != null) {
            OAuth2AuthorizationCode code = new OAuth2AuthorizationCode(
                    doc.getAuthorizationCodeValue(), doc.getAuthorizationCodeIssuedAt(), doc.getAuthorizationCodeExpiresAt());
            builder.token(code, metadata -> metadata.putAll(parseMap(doc.getAuthorizationCodeMetadata())));
        }

        if (doc.getAccessTokenValue() != null) {
            OAuth2AccessToken.TokenType tokenType = OAuth2AccessToken.TokenType.BEARER.getValue()
                    .equalsIgnoreCase(doc.getAccessTokenType()) ? OAuth2AccessToken.TokenType.BEARER : null;
            Set<String> scopes = doc.getAccessTokenScopes() == null ? Set.of() : doc.getAccessTokenScopes();
            OAuth2AccessToken accessToken = new OAuth2AccessToken(
                    tokenType, doc.getAccessTokenValue(), doc.getAccessTokenIssuedAt(), doc.getAccessTokenExpiresAt(), scopes);
            builder.token(accessToken, metadata -> metadata.putAll(parseMap(doc.getAccessTokenMetadata())));
        }

        if (doc.getRefreshTokenValue() != null) {
            OAuth2RefreshToken refreshToken = new OAuth2RefreshToken(
                    doc.getRefreshTokenValue(), doc.getRefreshTokenIssuedAt(), doc.getRefreshTokenExpiresAt());
            builder.token(refreshToken, metadata -> metadata.putAll(parseMap(doc.getRefreshTokenMetadata())));
        }

        if (doc.getOidcIdTokenValue() != null) {
            OidcIdToken idToken = new OidcIdToken(
                    doc.getOidcIdTokenValue(), doc.getOidcIdTokenIssuedAt(), doc.getOidcIdTokenExpiresAt(),
                    parseMap(doc.getOidcIdTokenClaims()));
            builder.token(idToken, metadata -> metadata.putAll(parseMap(doc.getOidcIdTokenMetadata())));
        }

        return builder.build();
    }

    // ---- mapping: OAuth2Authorization -> document ----

    private OAuth2AuthorizationDocument toDocument(OAuth2Authorization authorization) {
        OAuth2AuthorizationDocument doc = new OAuth2AuthorizationDocument();
        doc.setId(authorization.getId());
        doc.setRegisteredClientId(authorization.getRegisteredClientId());
        doc.setPrincipalName(authorization.getPrincipalName());
        doc.setAuthorizationGrantType(authorization.getAuthorizationGrantType().getValue());
        doc.setAuthorizedScopes(new HashSet<>(authorization.getAuthorizedScopes()));
        doc.setAttributes(writeMap(authorization.getAttributes()));

        String state = authorization.getAttribute(OAuth2ParameterNames.STATE);
        doc.setState(state);

        OAuth2Authorization.Token<OAuth2AuthorizationCode> code = authorization.getToken(OAuth2AuthorizationCode.class);
        if (code != null) {
            doc.setAuthorizationCodeValue(code.getToken().getTokenValue());
            doc.setAuthorizationCodeIssuedAt(code.getToken().getIssuedAt());
            doc.setAuthorizationCodeExpiresAt(code.getToken().getExpiresAt());
            doc.setAuthorizationCodeMetadata(writeMap(code.getMetadata()));
        }

        OAuth2Authorization.Token<OAuth2AccessToken> accessToken = authorization.getToken(OAuth2AccessToken.class);
        if (accessToken != null) {
            doc.setAccessTokenValue(accessToken.getToken().getTokenValue());
            doc.setAccessTokenIssuedAt(accessToken.getToken().getIssuedAt());
            doc.setAccessTokenExpiresAt(accessToken.getToken().getExpiresAt());
            doc.setAccessTokenMetadata(writeMap(accessToken.getMetadata()));
            doc.setAccessTokenType(accessToken.getToken().getTokenType().getValue());
            if (!accessToken.getToken().getScopes().isEmpty()) {
                doc.setAccessTokenScopes(new HashSet<>(accessToken.getToken().getScopes()));
            }
        }

        OAuth2Authorization.Token<OAuth2RefreshToken> refreshToken = authorization.getRefreshToken();
        if (refreshToken != null) {
            doc.setRefreshTokenValue(refreshToken.getToken().getTokenValue());
            doc.setRefreshTokenIssuedAt(refreshToken.getToken().getIssuedAt());
            doc.setRefreshTokenExpiresAt(refreshToken.getToken().getExpiresAt());
            doc.setRefreshTokenMetadata(writeMap(refreshToken.getMetadata()));
        }

        OAuth2Authorization.Token<OidcIdToken> idToken = authorization.getToken(OidcIdToken.class);
        if (idToken != null) {
            doc.setOidcIdTokenValue(idToken.getToken().getTokenValue());
            doc.setOidcIdTokenIssuedAt(idToken.getToken().getIssuedAt());
            doc.setOidcIdTokenExpiresAt(idToken.getToken().getExpiresAt());
            doc.setOidcIdTokenMetadata(writeMap(idToken.getMetadata()));
            doc.setOidcIdTokenClaims(writeMap(idToken.getToken().getClaims()));
        }

        return doc;
    }

    private AuthorizationGrantType resolveGrantType(String value) {
        if (AuthorizationGrantType.AUTHORIZATION_CODE.getValue().equals(value)) {
            return AuthorizationGrantType.AUTHORIZATION_CODE;
        } else if (AuthorizationGrantType.CLIENT_CREDENTIALS.getValue().equals(value)) {
            return AuthorizationGrantType.CLIENT_CREDENTIALS;
        } else if (AuthorizationGrantType.REFRESH_TOKEN.getValue().equals(value)) {
            return AuthorizationGrantType.REFRESH_TOKEN;
        }
        return new AuthorizationGrantType(value);
    }

    private Map<String, Object> parseMap(String data) {
        if (data == null) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(data, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse persisted authorization data", e);
        }
    }

    private String writeMap(Map<String, Object> data) {
        try {
            return objectMapper.writeValueAsString(data);
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to serialize authorization data", e);
        }
    }
}
