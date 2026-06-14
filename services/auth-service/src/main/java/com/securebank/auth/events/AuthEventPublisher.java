package com.securebank.auth.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securebank.auth.config.KafkaTopicsConfig;
import com.securebank.auth.domain.AuthEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes {@link AuthEvent}s to the Kafka {@code auth.events} topic as JSON, keyed by user id so a
 * user's events land on the same partition (ordered). Publishing failures are logged but never
 * propagate — auditing must not break the primary authentication flow.
 */
@Component
public class AuthEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(AuthEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public AuthEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(AuthEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            String key = event.userId() != null ? event.userId() : event.clientId();
            kafkaTemplate.send(KafkaTopicsConfig.AUTH_EVENTS_TOPIC, key, payload)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish {} event {}", event.eventType(), event.eventId(), ex);
                        }
                    });
        } catch (Exception e) {
            log.error("Failed to serialize auth event {}", event.eventId(), e);
        }
    }
}
