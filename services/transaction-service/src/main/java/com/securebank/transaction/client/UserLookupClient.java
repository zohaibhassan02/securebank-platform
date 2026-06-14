package com.securebank.transaction.client;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Optional;

/**
 * Resolves/validates a recipient by email against auth-service, propagating the caller's bearer token
 * so the call is authorized as the original user.
 */
@Component
public class UserLookupClient {

    private final WebClient authServiceWebClient;

    public UserLookupClient(WebClient authServiceWebClient) {
        this.authServiceWebClient = authServiceWebClient;
    }

    /**
     * @return the recipient if found; {@link Optional#empty()} if auth-service reports no such user (404)
     * @throws org.springframework.web.reactive.function.client.WebClientException on transport/other errors
     */
    public Optional<RecipientUser> lookupByEmail(String email, String bearerToken) {
        try {
            RecipientUser user = authServiceWebClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/api/v1/users/lookup")
                            .queryParam("email", email).build())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                    .retrieve()
                    .bodyToMono(RecipientUser.class)
                    .block();
            return Optional.ofNullable(user);
        } catch (WebClientResponseException.NotFound notFound) {
            return Optional.empty();
        }
    }

    public record RecipientUser(String id, String email) {
    }
}
