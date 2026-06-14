package com.securebank.wallet.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securebank.wallet.config.KafkaTopicsConfig;
import com.securebank.wallet.service.TransferProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes {@code transaction.events}, acting on {@code TRANSFER_REQUESTED} to move funds between
 * wallets. Other event types (including this service's own results) are ignored.
 */
@Component
public class TransferRequestConsumer {

    private static final Logger log = LoggerFactory.getLogger(TransferRequestConsumer.class);
    private static final String TRANSFER_REQUESTED = "TRANSFER_REQUESTED";

    private final ObjectMapper objectMapper;
    private final TransferProcessor transferProcessor;

    public TransferRequestConsumer(ObjectMapper objectMapper, TransferProcessor transferProcessor) {
        this.objectMapper = objectMapper;
        this.transferProcessor = transferProcessor;
    }

    @KafkaListener(topics = KafkaTopicsConfig.TRANSACTION_EVENTS_TOPIC, groupId = "wallet-service-transfers")
    public void onTransactionEvent(String payload) {
        TransferEventMessage event;
        try {
            event = objectMapper.readValue(payload, TransferEventMessage.class);
        } catch (Exception e) {
            log.error("Discarding unparseable transaction event payload: {}", payload, e);
            return;
        }

        if (!TRANSFER_REQUESTED.equals(event.eventType())) {
            return;
        }
        transferProcessor.process(event);
    }
}
