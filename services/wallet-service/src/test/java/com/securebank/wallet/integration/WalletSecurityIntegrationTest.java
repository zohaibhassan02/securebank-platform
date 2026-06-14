package com.securebank.wallet.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.securebank.wallet.domain.WalletStatus;
import com.securebank.wallet.persistence.WalletDocument;
import com.securebank.wallet.repository.WalletRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies JWT enforcement on the wallet API against a real resource-server decoder fed by a
 * WireMock-served JWK set: no token and an expired token are rejected (401), a valid token is
 * accepted (200).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class WalletSecurityIntegrationTest {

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
        wireMock.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlEqualTo("/oauth2/jwks"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(new JWKSet(signingKey.toPublicJWK()).toString())));
    }

    @AfterAll
    static void stopWireMock() {
        wireMock.stop();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> mongo.getReplicaSetUrl("wallet_db"));
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> wireMock.baseUrl() + "/oauth2/jwks");
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private WalletRepository wallets;

    @Test
    void requestWithoutJwtIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/wallets/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void requestWithExpiredJwtIsUnauthorized() throws Exception {
        String token = signedJwt("carol@example.com",
                Instant.now().minus(20, ChronoUnit.MINUTES), Instant.now().minus(10, ChronoUnit.MINUTES));
        mockMvc.perform(get("/api/v1/wallets/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void requestWithValidJwtSucceeds() throws Exception {
        String email = "dave@example.com";
        seedWallet(email);
        String token = signedJwt(email,
                Instant.now().minus(1, ChronoUnit.MINUTES), Instant.now().plus(10, ChronoUnit.MINUTES));

        mockMvc.perform(get("/api/v1/wallets/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(email))
                .andExpect(jsonPath("$.currency").value("USD"));
    }

    private void seedWallet(String userId) {
        WalletDocument doc = new WalletDocument();
        doc.setUserId(userId);
        doc.setBalance(BigDecimal.ZERO);
        doc.setCurrency("USD");
        doc.setStatus(WalletStatus.ACTIVE);
        doc.setCreatedAt(Instant.now());
        doc.setUpdatedAt(Instant.now());
        wallets.save(doc);
    }

    private String signedJwt(String subject, Instant issuedAt, Instant expiresAt) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(subject)
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(expiresAt))
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }
}
