package com.securebank.transaction.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.securebank.transaction.domain.TransferStatus;
import com.securebank.transaction.repository.TransferRepository;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Drives the initiator side of the saga end to end against real Mongo + Kafka, with auth-service
 * (JWKS + recipient lookup) stubbed by WireMock: POST creates a PENDING transfer and emits
 * TRANSFER_REQUESTED; consuming a TRANSFER_COMPLETED flips it to COMPLETED; a repeated
 * Idempotency-Key returns the same transfer.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TransferIntegrationTest {

    @Container
    static MongoDBContainer mongo = new MongoDBContainer(DockerImageName.parse("mongo:7"));

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.7.1")).withKraft();

    static final WireMockServer wireMock = new WireMockServer(options().dynamicPort());
    static RSAKey signingKey;

    @BeforeAll
    static void startInfra() throws Exception {
        signingKey = new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
        wireMock.start();
        wireMock.stubFor(get(urlEqualTo("/oauth2/jwks")).willReturn(aResponse()
                .withStatus(200).withHeader("Content-Type", "application/json")
                .withBody(new JWKSet(signingKey.toPublicJWK()).toString())));
        // Recipient lookup resolves bob.
        wireMock.stubFor(get(urlPathEqualTo("/api/v1/users/lookup"))
                .withQueryParam("email", com.github.tomakehurst.wiremock.client.WireMock.equalTo("bob@example.com"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"id-bob\",\"email\":\"bob@example.com\"}")));
    }

    @AfterAll
    static void stop() {
        wireMock.stop();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> mongo.getReplicaSetUrl("transaction_db"));
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> wireMock.baseUrl() + "/oauth2/jwks");
        registry.add("securebank.transaction.auth-service-base-uri", wireMock::baseUrl);
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired
    private TransferRepository transfers;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void createTransfer_isPendingAndEmitsTransferRequested() throws Exception {
        try (KafkaConsumer<String, String> consumer = consumer()) {
            String body = mockMvc.perform(post("/api/v1/transactions/transfers")
                            .header("Authorization", "Bearer " + token("alice@example.com"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"toUserEmail\":\"bob@example.com\",\"amount\":30.00,\"currency\":\"USD\"}"))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.fromUserId").value("alice@example.com"))
                    .andReturn().getResponse().getContentAsString();
            String transferId = objectMapper.readTree(body).get("id").asText();

            assertRequestedEventSeen(consumer, transferId);
        }
    }

    @Test
    void completedResultEvent_marksTransferCompleted() throws Exception {
        String body = mockMvc.perform(post("/api/v1/transactions/transfers")
                        .header("Authorization", "Bearer " + token("alice@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toUserEmail\":\"bob@example.com\",\"amount\":12.50,\"currency\":\"USD\"}"))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String transferId = objectMapper.readTree(body).get("id").asText();

        kafkaTemplate.send("transaction.events", transferId, """
                {"eventId":"%s","eventType":"TRANSFER_COMPLETED","transferId":"%s",
                 "fromUserId":"alice@example.com","toUserId":"bob@example.com","amount":12.50,"currency":"USD"}"""
                .formatted(UUID.randomUUID(), transferId));

        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(transfers.findById(transferId).orElseThrow().status())
                        .isEqualTo(TransferStatus.COMPLETED));
    }

    @Test
    void repeatedIdempotencyKey_returnsTheSameTransfer() throws Exception {
        String key = UUID.randomUUID().toString();
        String first = createWithKey(key);
        String second = createWithKey(key);
        assertThat(second).isEqualTo(first);
    }

    private String createWithKey(String idempotencyKey) throws Exception {
        String body = mockMvc.perform(post("/api/v1/transactions/transfers")
                        .header("Authorization", "Bearer " + token("alice@example.com"))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toUserEmail\":\"bob@example.com\",\"amount\":5.00,\"currency\":\"USD\"}"))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asText();
    }

    private void assertRequestedEventSeen(KafkaConsumer<String, String> consumer, String transferId) {
        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(20)).until(() -> {
            ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
            for (ConsumerRecord<String, String> record : records) {
                JsonNode node = objectMapper.readTree(record.value());
                if (transferId.equals(node.path("transferId").asText())
                        && "TRANSFER_REQUESTED".equals(node.path("eventType").asText())) {
                    return true;
                }
            }
            return false;
        });
    }

    private KafkaConsumer<String, String> consumer() {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props);
        consumer.subscribe(List.of("transaction.events"));
        return consumer;
    }

    private String token(String subject) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(subject)
                .issueTime(Date.from(Instant.now().minus(1, ChronoUnit.MINUTES)))
                .expirationTime(Date.from(Instant.now().plus(10, ChronoUnit.MINUTES)))
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }
}
