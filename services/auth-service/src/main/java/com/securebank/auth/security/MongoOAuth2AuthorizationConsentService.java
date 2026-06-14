package com.securebank.auth.security;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsent;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * MongoDB-backed {@link OAuth2AuthorizationConsentService}. First-party clients disable consent, so
 * this is primarily for completeness and any future third-party clients.
 */
@Service
public class MongoOAuth2AuthorizationConsentService implements OAuth2AuthorizationConsentService {

    private final OAuth2AuthorizationConsentDocumentRepository consents;
    private final RegisteredClientRepository registeredClientRepository;

    public MongoOAuth2AuthorizationConsentService(OAuth2AuthorizationConsentDocumentRepository consents,
                                                  RegisteredClientRepository registeredClientRepository) {
        this.consents = consents;
        this.registeredClientRepository = registeredClientRepository;
    }

    @Override
    public void save(OAuth2AuthorizationConsent authorizationConsent) {
        Assert.notNull(authorizationConsent, "authorizationConsent cannot be null");
        OAuth2AuthorizationConsentDocument doc = new OAuth2AuthorizationConsentDocument();
        doc.setId(OAuth2AuthorizationConsentDocument.compositeId(
                authorizationConsent.getRegisteredClientId(), authorizationConsent.getPrincipalName()));
        doc.setRegisteredClientId(authorizationConsent.getRegisteredClientId());
        doc.setPrincipalName(authorizationConsent.getPrincipalName());
        doc.setAuthorities(authorizationConsent.getAuthorities().stream()
                .map(org.springframework.security.core.GrantedAuthority::getAuthority)
                .collect(Collectors.toCollection(HashSet::new)));
        consents.save(doc);
    }

    @Override
    public void remove(OAuth2AuthorizationConsent authorizationConsent) {
        Assert.notNull(authorizationConsent, "authorizationConsent cannot be null");
        consents.deleteByRegisteredClientIdAndPrincipalName(
                authorizationConsent.getRegisteredClientId(), authorizationConsent.getPrincipalName());
    }

    @Override
    public OAuth2AuthorizationConsent findById(String registeredClientId, String principalName) {
        Assert.hasText(registeredClientId, "registeredClientId cannot be empty");
        Assert.hasText(principalName, "principalName cannot be empty");
        return consents.findByRegisteredClientIdAndPrincipalName(registeredClientId, principalName)
                .map(this::toObject)
                .orElse(null);
    }

    private OAuth2AuthorizationConsent toObject(OAuth2AuthorizationConsentDocument doc) {
        RegisteredClient registeredClient = registeredClientRepository.findById(doc.getRegisteredClientId());
        if (registeredClient == null) {
            throw new org.springframework.dao.DataRetrievalFailureException(
                    "The RegisteredClient with id '" + doc.getRegisteredClientId() + "' was not found.");
        }
        OAuth2AuthorizationConsent.Builder builder =
                OAuth2AuthorizationConsent.withId(doc.getRegisteredClientId(), doc.getPrincipalName());
        if (doc.getAuthorities() != null) {
            doc.getAuthorities().forEach(authority -> builder.authority(new SimpleGrantedAuthority(authority)));
        }
        return builder.build();
    }
}
