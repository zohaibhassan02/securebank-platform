package com.securebank.auth.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Declares the topics this service owns. {@code KafkaAdmin} creates any {@link NewTopic} beans on
 * startup, which is required because the local broker has auto-topic-creation disabled.
 */
@Configuration
public class KafkaTopicsConfig {

    public static final String AUTH_EVENTS_TOPIC = "auth.events";

    @Bean
    public NewTopic authEventsTopic() {
        return TopicBuilder.name(AUTH_EVENTS_TOPIC)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
