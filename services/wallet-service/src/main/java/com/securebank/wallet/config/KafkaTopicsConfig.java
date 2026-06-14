package com.securebank.wallet.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicsConfig {

    public static final String AUTH_EVENTS_TOPIC = "auth.events";
    public static final String WALLET_EVENTS_TOPIC = "wallet.events";
    /** Owned by transaction-service; this service both consumes (TRANSFER_REQUESTED) and produces (results) on it. */
    public static final String TRANSACTION_EVENTS_TOPIC = "transaction.events";

    /** This service owns {@code wallet.events}; {@code auth.events} is owned by auth-service. */
    @Bean
    public NewTopic walletEventsTopic() {
        return TopicBuilder.name(WALLET_EVENTS_TOPIC)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
