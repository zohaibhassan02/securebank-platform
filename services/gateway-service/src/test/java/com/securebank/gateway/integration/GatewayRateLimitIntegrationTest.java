package com.securebank.gateway.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Boots the gateway against a real Redis (Testcontainers) and a WireMock upstream, verifying that
 * requests proxy through and that exceeding the strict per-IP limit on a credential endpoint returns
 * HTTP 429.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class GatewayRateLimitIntegrationTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7"))
            .withExposedPorts(6379);

    static final WireMockServer wireMock = new WireMockServer(options().dynamicPort());

    static {
        wireMock.start();
        wireMock.stubFor(post(urlEqualTo("/oauth2/token"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"access_token\":\"stub\"}")));
    }

    @AfterAll
    static void stopWireMock() {
        wireMock.stop();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        registry.add("AUTH_SERVICE_URI", wireMock::baseUrl);
    }

    @LocalServerPort
    int port;

    private WebTestClient client() {
        return WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Test
    void proxiesToUpstreamAndStampsCorrelationId() {
        // Distinct client IP so this test's rate-limit bucket is independent of the burst test below.
        client().post().uri("/auth/oauth2/token")
                .header("X-Forwarded-For", "203.0.113.10")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().exists("X-Correlation-Id")
                .expectBody().jsonPath("$.access_token").isEqualTo("stub");
    }

    @Test
    void returns429WhenTheStrictPerIpLimitIsExceeded() {
        // Strict bucket allows a burst of 20; firing well beyond that must produce at least one 429.
        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            statuses.add(client().post().uri("/auth/oauth2/token")
                    .header("X-Forwarded-For", "203.0.113.20")
                    .exchange()
                    .returnResult(Void.class)
                    .getStatus()
                    .value());
        }

        long throttled = statuses.stream().filter(s -> s == HttpStatus.TOO_MANY_REQUESTS.value()).count();
        long ok = statuses.stream().filter(s -> s == HttpStatus.OK.value()).count();
        assertThat(ok).isGreaterThan(0);
        assertThat(throttled).as("expected some requests to be rate-limited, got statuses %s", statuses)
                .isGreaterThan(0);
    }
}
