package com.securebank.transaction.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securebank.transaction.config.KafkaTopicsConfig;
import com.securebank.transaction.domain.TransferEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes {@link TransferEvent}s (currently {@code TRANSFER_REQUESTED}) to {@code transaction.events},
 * keyed by transferId.
 */
@Component
public class TransactionEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(TransactionEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public TransactionEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(TransferEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(KafkaTopicsConfig.TRANSACTION_EVENTS_TOPIC, event.transferId(), payload)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish {} for transfer {}", event.eventType(), event.transferId(), ex);
                        }
                    });
        } catch (Exception e) {
            log.error("Failed to serialize transfer event for transfer {}", event.transferId(), e);
        }
    }
}
