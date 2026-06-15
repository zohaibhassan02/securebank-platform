package com.securebank.auth.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.securebank.auth.service.ClientService;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end coverage against real MongoDB and Kafka (Testcontainers): registration, the
 * client-credentials and authorization-code-with-PKCE grants, refresh-token rotation, theft
 * detection on reuse, and publication of auth events to {@code auth.events}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AuthFlowIntegrationTest {

    @Container
    static MongoDBContainer mongo = new MongoDBContainer(DockerImageName.parse("mongo:7"));

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.7.1")).withKraft();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> mongo.getReplicaSetUrl("auth_db"));
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("securebank.auth.issuer", () -> "http://localhost:9000");
        // Dev-only 32-byte key (base64) for encrypting signing keys during tests.
        registry.add("securebank.auth.master-key", () -> "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        registry.add("spring.profiles.active", () -> "default");
    }

    private static final String SPA_CLIENT = "spa-client";
    private static final String SERVICE_CLIENT = "service-client";
    private static final String REDIRECT_URI = "https://app.example.com/callback";
    private static final String USER_EMAIL = "alice@example.com";
    private static final String USER_PASSWORD = "sup3r-secret-passphrase";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ClientService clientService;
    @Autowired
    private com.securebank.auth.repository.OAuth2ClientRepository clientRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private String serviceClientSecret;
    private String webClientSecret;

    @BeforeEach
    void seedClients() {
        // Recreate from scratch each test so the one-time client secrets are always captured
        // (JUnit uses a fresh instance per method, but the Mongo container is shared).
        clientRepository.deleteAll();

        // Confidential client for the authorization-code + PKCE flow. SAS only issues refresh tokens
        // to authenticated (confidential) clients, so this client carries a secret; PKCE is still
        // enforced because the authorization request includes a code_challenge.
        webClientSecret = clientService.register(new ClientService.RegisterCommand(
                SPA_CLIENT, false,
                Set.of("authorization_code", "refresh_token"),
                Set.of("openid", "profile"),
                Set.of(REDIRECT_URI),
                Set.of(),
                Duration.ofMinutes(15), Duration.ofDays(7))).clientSecret();

        serviceClientSecret = clientService.register(new ClientService.RegisterCommand(
                SERVICE_CLIENT, false,
                Set.of("client_credentials"),
                Set.of("wallet.read"),
                Set.of(),
                Set.of(),
                Duration.ofMinutes(15), null)).clientSecret();
    }

    @Test
    void registersUserAndPublishesUserRegisteredEvent() throws Exception {
        try (KafkaConsumer<String, String> consumer = newConsumer()) {
            registerUser(USER_EMAIL);
            assertEventTypeSeen(consumer, "USER_REGISTERED");
        }
    }

    @Test
    void clientCredentialsGrantIssuesAccessToken() throws Exception {
        mockMvc.perform(post("/oauth2/token")
                        .with(httpBasic(SERVICE_CLIENT, serviceClientSecret))
                        .param("grant_type", "client_credentials")
                        .param("scope", "wallet.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").exists())
                .andExpect(jsonPath("$.token_type").value("Bearer"));
    }

    @Test
    void authorizationCodeWithPkceRotatesRefreshTokenAndDetectsReuse() throws Exception {
        registerUser("bob@example.com");

        String codeVerifier = randomUrlSafe();
        String codeChallenge = s256(codeVerifier);

        // 1) Log in (form login) to establish an authenticated session for the authorize step.
        MockHttpSession session = (MockHttpSession) mockMvc.perform(post("/login")
                        .param("username", "bob@example.com")
                        .param("password", USER_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andReturn().getRequest().getSession();

        // 2) Authorize within that session -> redirect carrying the code.
        // NB: SAS reads the authorization request from the URL query string, so the parameters must
        // live in the URI (MockMvc .param() only populates the servlet parameter map, and MockMvc
        // does not URL-decode query values). We therefore use values that need no encoding: a single
        // "openid" scope (no space) and a raw redirect_uri (colons/slashes are legal in a query value).
        String authorizeUrl = "/oauth2/authorize?response_type=code"
                + "&client_id=" + SPA_CLIENT
                + "&scope=openid"
                + "&redirect_uri=" + REDIRECT_URI
                + "&code_challenge=" + codeChallenge
                + "&code_challenge_method=S256"
                + "&state=xyz";
        MvcResult authorize = mockMvc.perform(get(authorizeUrl).session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String location = authorize.getResponse().getHeader("Location");
        assertThat(location).as("authorize redirect Location").contains(REDIRECT_URI);
        String code = queryParam(location, "code");
        assertThat(code).isNotBlank();

        // 2) Exchange the code (+ PKCE verifier) for tokens.
        JsonNode firstTokens = objectMapper.readTree(mockMvc.perform(post("/oauth2/token")
                        .with(httpBasic(SPA_CLIENT, webClientSecret))
                        .param("grant_type", "authorization_code")
                        .param("code", code)
                        .param("redirect_uri", REDIRECT_URI)
                        .param("code_verifier", codeVerifier))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refresh_token").exists())
                .andReturn().getResponse().getContentAsString());
        String accessToken = firstTokens.get("access_token").asText();
        String refreshTokenV1 = firstTokens.get("refresh_token").asText();

        // The access token authenticates against the resource endpoints.
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("bob@example.com"));

        // 3) Rotate: refreshing yields a brand-new refresh token.
        JsonNode rotated = objectMapper.readTree(mockMvc.perform(post("/oauth2/token")
                        .with(httpBasic(SPA_CLIENT, webClientSecret))
                        .param("grant_type", "refresh_token")
                        .param("refresh_token", refreshTokenV1))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String refreshTokenV2 = rotated.get("refresh_token").asText();
        assertThat(refreshTokenV2).isNotEqualTo(refreshTokenV1);

        // 4) Reuse of the rotated-out token is theft -> 401 and the whole family is revoked.
        try (KafkaConsumer<String, String> consumer = newConsumer()) {
            mockMvc.perform(post("/oauth2/token")
                            .with(httpBasic(SPA_CLIENT, webClientSecret))
                            .param("grant_type", "refresh_token")
                            .param("refresh_token", refreshTokenV1))
                    .andExpect(status().isUnauthorized());

            assertEventTypeSeen(consumer, "SUSPICIOUS_ACTIVITY");
        }

        // 5) The successor token is now dead too (family revoked).
        mockMvc.perform(post("/oauth2/token")
                        .with(httpBasic(SPA_CLIENT, webClientSecret))
                        .param("grant_type", "refresh_token")
                        .param("refresh_token", refreshTokenV2))
                .andExpect(status().is4xxClientError());
    }

    // ---- helpers ----

    private void registerUser(String email) throws Exception {
        mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + USER_PASSWORD + "\"}"))
                .andExpect(status().isCreated());
    }

    private KafkaConsumer<String, String> newConsumer() {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props);
        consumer.subscribe(List.of("auth.events"));
        return consumer;
    }

    private void assertEventTypeSeen(KafkaConsumer<String, String> consumer, String expectedType) {
        List<String> seen = new ArrayList<>();
        await().atMost(Duration.ofSeconds(20)).until(() -> {
            ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
            for (ConsumerRecord<String, String> record : records) {
                seen.add(objectMapper.readTree(record.value()).get("eventType").asText());
            }
            return seen.contains(expectedType);
        });
        assertThat(seen).contains(expectedType);
    }

    private static String queryParam(String location, String name) {
        return UriComponentsBuilder.fromUriString(location).build().getQueryParams().getFirst(name);
    }

    private static String randomUrlSafe() {
        byte[] bytes = new byte[32];
        new java.security.SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String s256(String verifier) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }
}
