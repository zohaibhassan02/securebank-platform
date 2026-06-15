package com.securebank.transaction.client;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.securebank.transaction.config.TransactionProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.Optional;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the recipient lookup encodes the email query value correctly. WireMock URL-decodes the
 * incoming query string, so a {@code withQueryParam(equalTo("alice+tag@example.com"))} stub only
 * matches when the client transmits the '+' as {@code %2B}; a bare '+' would arrive decoded as a
 * space and miss the stub (returning 404). This is the regression guard for the '+'-in-email bug.
 */
class UserLookupClientTest {

    private WireMockServer wireMock;
    private UserLookupClient client;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(options().dynamicPort());
        wireMock.start();
        WebClient webClient = WebClient.builder().baseUrl(wireMock.baseUrl()).build();
        TransactionProperties properties =
                new TransactionProperties(wireMock.baseUrl(), Duration.ofSeconds(5));
        client = new UserLookupClient(webClient, properties);
    }

    @AfterEach
    void tearDown() {
        wireMock.stop();
    }

    @Test
    void lookupByEmail_encodesPlusSoTheServerSeesTheLiteralAddress() {
        String email = "alice+tag@example.com";
        wireMock.stubFor(get(urlPathEqualTo("/api/v1/users/lookup"))
                .withQueryParam("email", equalTo(email))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"id-alice\",\"email\":\"alice+tag@example.com\"}")));

        Optional<UserLookupClient.RecipientUser> result = client.lookupByEmail(email, "token-123");

        assertThat(result).isPresent();
        assertThat(result.orElseThrow().email()).isEqualTo(email);
        // The '+' must have been transmitted as %2B, not as a bare '+' (which decodes to a space).
        wireMock.verify(getRequestedFor(urlPathEqualTo("/api/v1/users/lookup"))
                .withQueryParam("email", equalTo(email)));
    }

    @Test
    void lookupByEmail_propagatesBearerToken() {
        String email = "bob@example.com";
        wireMock.stubFor(get(urlPathEqualTo("/api/v1/users/lookup"))
                .withQueryParam("email", equalTo(email))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"id-bob\",\"email\":\"bob@example.com\"}")));

        client.lookupByEmail(email, "token-xyz");

        wireMock.verify(getRequestedFor(urlPathEqualTo("/api/v1/users/lookup"))
                .withHeader("Authorization", equalTo("Bearer token-xyz")));
    }

    @Test
    void lookupByEmail_returnsEmptyOnNotFound() {
        wireMock.stubFor(get(urlPathEqualTo("/api/v1/users/lookup"))
                .willReturn(aResponse().withStatus(404)));

        assertThat(client.lookupByEmail("nobody@example.com", "token-123")).isEmpty();
    }
}
