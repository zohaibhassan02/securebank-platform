package com.securebank.wallet.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securebank.wallet.config.KafkaTopicsConfig;
import com.securebank.wallet.domain.WalletEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes {@link WalletEvent}s to {@code wallet.events} as JSON, keyed by user id. Failures are
 * logged but never propagate, so event publication can't roll back a completed wallet operation.
 */
@Component
public class WalletEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(WalletEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public WalletEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(WalletEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(KafkaTopicsConfig.WALLET_EVENTS_TOPIC, event.userId(), payload)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish {} event {}", event.eventType(), event.eventId(), ex);
                        }
                    });
        } catch (Exception e) {
            log.error("Failed to serialize wallet event {}", event.eventId(), e);
        }
    }
}
