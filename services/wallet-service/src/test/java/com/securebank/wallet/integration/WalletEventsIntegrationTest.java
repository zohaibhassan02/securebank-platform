package com.securebank.wallet.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.securebank.wallet.persistence.WalletDocument;
import com.securebank.wallet.repository.WalletRepository;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Verifies the auth.events -> wallet provisioning path against real Mongo + Kafka: a USER_REGISTERED
 * event creates a wallet and emits WALLET_CREATED, and redelivery of the same event id is idempotent.
 */
@SpringBootTest
@Testcontainers
class WalletEventsIntegrationTest {

    @Container
    static MongoDBContainer mongo = new MongoDBContainer(DockerImageName.parse("mongo:7"));

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.7.1")).withKraft();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> mongo.getReplicaSetUrl("wallet_db"));
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired
    private WalletRepository wallets;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void userRegisteredEventCreatesWalletEmitsWalletCreatedAndIsIdempotent() throws Exception {
        String email = "bob@example.com";
        String eventId = UUID.randomUUID().toString();
        String payload = """
                {"eventId":"%s","eventType":"USER_REGISTERED","userId":"507f1f77bcf86cd799439011",
                 "metadata":{"email":"%s"}}""".formatted(eventId, email);

        try (KafkaConsumer<String, String> walletEvents = consumer("wallet.events")) {
            kafkaTemplate.send("auth.events", email, payload);

            // Wallet provisioned with a zero balance in the configured base currency.
            await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
                WalletDocument wallet = wallets.findByUserId(email).orElse(null);
                assertThat(wallet).isNotNull();
                assertThat(wallet.getBalance()).isEqualByComparingTo("0");
                assertThat(wallet.getCurrency()).isEqualTo("USD");
            });

            assertEventTypeSeen(walletEvents, "WALLET_CREATED", email);

            // Redelivery of the same event id must not create a second wallet.
            kafkaTemplate.send("auth.events", email, payload);
            await().during(Duration.ofSeconds(3)).atMost(Duration.ofSeconds(6))
                    .untilAsserted(() -> assertThat(wallets.count()).isEqualTo(1));
        }
    }

    private KafkaConsumer<String, String> consumer(String topic) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props);
        consumer.subscribe(List.of(topic));
        return consumer;
    }

    private void assertEventTypeSeen(KafkaConsumer<String, String> consumer, String eventType, String userId) {
        await().atMost(Duration.ofSeconds(20)).until(() -> {
            ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
            for (ConsumerRecord<String, String> record : records) {
                JsonNode node = objectMapper.readTree(record.value());
                if (eventType.equals(node.path("eventType").asText())
                        && userId.equals(node.path("userId").asText())) {
                    return true;
                }
            }
            return false;
        });
    }
}
