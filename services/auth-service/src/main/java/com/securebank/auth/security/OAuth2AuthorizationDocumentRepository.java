package com.securebank.auth.security;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.Optional;

public interface OAuth2AuthorizationDocumentRepository extends MongoRepository<OAuth2AuthorizationDocument, String> {

    Optional<OAuth2AuthorizationDocument> findByState(String state);

    Optional<OAuth2AuthorizationDocument> findByAuthorizationCodeValue(String authorizationCode);

    Optional<OAuth2AuthorizationDocument> findByAccessTokenValue(String accessToken);

    Optional<OAuth2AuthorizationDocument> findByRefreshTokenValue(String refreshToken);

    Optional<OAuth2AuthorizationDocument> findByOidcIdTokenValue(String idToken);

    /**
     * Lookup when the token type is unknown — matches the value against any token column.
     */
    @Query("{ $or: [ { 'state': ?0 }, { 'authorizationCodeValue': ?0 }, { 'accessTokenValue': ?0 }, "
            + "{ 'refreshTokenValue': ?0 }, { 'oidcIdTokenValue': ?0 } ] }")
    Optional<OAuth2AuthorizationDocument> findByAnyTokenValue(String token);
}
