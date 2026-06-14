package com.securebank.auth.security;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface OAuth2AuthorizationConsentDocumentRepository
        extends MongoRepository<OAuth2AuthorizationConsentDocument, String> {

    Optional<OAuth2AuthorizationConsentDocument> findByRegisteredClientIdAndPrincipalName(
            String registeredClientId, String principalName);

    void deleteByRegisteredClientIdAndPrincipalName(String registeredClientId, String principalName);
}
