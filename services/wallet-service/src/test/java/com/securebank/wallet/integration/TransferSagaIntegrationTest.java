package com.securebank.wallet.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.securebank.wallet.domain.WalletStatus;
import com.securebank.wallet.persistence.WalletDocument;
import com.securebank.wallet.repository.ProcessedTransferRepository;
import com.securebank.wallet.repository.WalletRepository;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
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

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * The wallet-side end-to-end of a transfer saga against real Mongo + Kafka: a TRANSFER_REQUESTED
 * moves funds and emits TRANSFER_COMPLETED; an underfunded transfer fails and the sender's debit is
 * rolled back, emitting TRANSFER_FAILED.
 */
@SpringBootTest
@Testcontainers
class TransferSagaIntegrationTest {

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
    @Autowired
    private ProcessedTransferRepository processedTransfers;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void reset() {
        wallets.deleteAll();
        processedTransfers.deleteAll();
    }

    @Test
    void completedTransferMovesFundsAndEmitsCompleted() throws Exception {
        seedWallet("alice@example.com", "100.00");
        seedWallet("bob@example.com", "0.00");
        String transferId = UUID.randomUUID().toString();

        try (KafkaConsumer<String, String> consumer = consumer()) {
            kafkaTemplate.send("transaction.events", transferId,
                    transferRequested(transferId, "alice@example.com", "bob@example.com", "30.00"));

            assertResultEvent(consumer, transferId, "TRANSFER_COMPLETED");
            await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
                assertThat(balanceOf("alice@example.com")).isEqualByComparingTo("70.00");
                assertThat(balanceOf("bob@example.com")).isEqualByComparingTo("30.00");
            });
        }
    }

    @Test
    void underfundedTransferFailsAndRollsBackSenderDebit() throws Exception {
        seedWallet("carol@example.com", "10.00");
        seedWallet("dave@example.com", "0.00");
        String transferId = UUID.randomUUID().toString();

        try (KafkaConsumer<String, String> consumer = consumer()) {
            kafkaTemplate.send("transaction.events", transferId,
                    transferRequested(transferId, "carol@example.com", "dave@example.com", "50.00"));

            assertResultEvent(consumer, transferId, "TRANSFER_FAILED");
            // Sender's debit never stuck and recipient was untouched.
            await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
                assertThat(balanceOf("carol@example.com")).isEqualByComparingTo("10.00");
                assertThat(balanceOf("dave@example.com")).isEqualByComparingTo("0.00");
            });
        }
    }

    private void seedWallet(String userId, String balance) {
        WalletDocument doc = new WalletDocument();
        doc.setUserId(userId);
        doc.setBalance(new BigDecimal(balance));
        doc.setCurrency("USD");
        doc.setStatus(WalletStatus.ACTIVE);
        doc.setCreatedAt(Instant.now());
        doc.setUpdatedAt(Instant.now());
        wallets.save(doc);
    }

    private BigDecimal balanceOf(String userId) {
        return wallets.findByUserId(userId).orElseThrow().getBalance();
    }

    private String transferRequested(String transferId, String from, String to, String amount) {
        return """
                {"eventId":"%s","eventType":"TRANSFER_REQUESTED","transferId":"%s",
                 "fromUserId":"%s","toUserId":"%s","amount":%s,"currency":"USD"}"""
                .formatted(UUID.randomUUID(), transferId, from, to, amount);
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

    private void assertResultEvent(KafkaConsumer<String, String> consumer, String transferId, String expectedType) {
        await().atMost(Duration.ofSeconds(20)).until(() -> {
            ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
            for (ConsumerRecord<String, String> record : records) {
                JsonNode node = objectMapper.readTree(record.value());
                if (transferId.equals(node.path("transferId").asText())
                        && expectedType.equals(node.path("eventType").asText())) {
                    return true;
                }
            }
            return false;
        });
    }
}
