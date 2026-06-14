package com.securebank.wallet.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securebank.wallet.config.KafkaTopicsConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes transfer outcome events ({@code TRANSFER_COMPLETED}/{@code TRANSFER_FAILED}) back to
 * {@code transaction.events}, keyed by transferId so a transfer's events stay ordered.
 */
@Component
public class TransferResultPublisher {

    private static final Logger log = LoggerFactory.getLogger(TransferResultPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public TransferResultPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(TransferEventMessage event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(KafkaTopicsConfig.TRANSACTION_EVENTS_TOPIC, event.transferId(), payload)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish {} for transfer {}", event.eventType(), event.transferId(), ex);
                        }
                    });
        } catch (Exception e) {
            log.error("Failed to serialize transfer result for transfer {}", event.transferId(), e);
        }
    }
}
