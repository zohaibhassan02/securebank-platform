package com.securebank.transaction.client;

import com.securebank.transaction.config.TransactionProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Resolves/validates a recipient by email against auth-service, propagating the caller's bearer token
 * so the call is authorized as the original user.
 */
@Component
public class UserLookupClient {

    private final WebClient authServiceWebClient;
    private final String authServiceBaseUri;

    public UserLookupClient(WebClient authServiceWebClient, TransactionProperties properties) {
        this.authServiceWebClient = authServiceWebClient;
        this.authServiceBaseUri = properties.authServiceBaseUri();
    }

    /**
     * @return the recipient if found; {@link Optional#empty()} if auth-service reports no such user (404)
     * @throws org.springframework.web.reactive.function.client.WebClientException on transport/other errors
     */
    public Optional<RecipientUser> lookupByEmail(String email, String bearerToken) {
        try {
            RecipientUser user = authServiceWebClient.get()
                    .uri(lookupUri(email))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                    .retrieve()
                    .bodyToMono(RecipientUser.class)
                    .block();
            return Optional.ofNullable(user);
        } catch (WebClientResponseException.NotFound notFound) {
            return Optional.empty();
        }
    }

    /**
     * Builds the lookup URI with the email encoded as an {@code application/x-www-form-urlencoded}
     * query value. This matters for addresses containing '+' (e.g. {@code alice+tag@example.com}):
     * '+' is a legal query sub-delimiter, so Spring's URI encoders leave it untouched, yet the
     * server's {@code @RequestParam} form-decodes a bare '+' back into a space — turning the lookup
     * into a different, non-existent address. Pre-encoding to {@code %2B} and building with
     * {@code build(true)} (components already encoded) keeps the value intact end to end.
     */
    private URI lookupUri(String email) {
        String encodedEmail = URLEncoder.encode(email, StandardCharsets.UTF_8);
        return UriComponentsBuilder.fromUriString(authServiceBaseUri)
                .path("/api/v1/users/lookup")
                .queryParam("email", encodedEmail)
                .build(true)
                .toUri();
    }

    public record RecipientUser(String id, String email) {
    }
}
