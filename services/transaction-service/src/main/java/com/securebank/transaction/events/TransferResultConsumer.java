package com.securebank.transaction.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securebank.transaction.config.KafkaTopicsConfig;
import com.securebank.transaction.domain.TransferEvent;
import com.securebank.transaction.service.TransferService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes {@code transaction.events}, applying {@code TRANSFER_COMPLETED}/{@code TRANSFER_FAILED}
 * results from wallet-service to the stored transfer. {@code TRANSFER_REQUESTED} (this service's own
 * output) is ignored.
 */
@Component
public class TransferResultConsumer {

    private static final Logger log = LoggerFactory.getLogger(TransferResultConsumer.class);

    private final ObjectMapper objectMapper;
    private final TransferService transferService;

    public TransferResultConsumer(ObjectMapper objectMapper, TransferService transferService) {
        this.objectMapper = objectMapper;
        this.transferService = transferService;
    }

    @KafkaListener(topics = KafkaTopicsConfig.TRANSACTION_EVENTS_TOPIC, groupId = "transaction-service")
    public void onTransactionEvent(String payload) {
        TransferEvent event;
        try {
            event = objectMapper.readValue(payload, TransferEvent.class);
        } catch (Exception e) {
            log.error("Discarding unparseable transaction event payload: {}", payload, e);
            return;
        }

        if (TransferEvent.TRANSFER_COMPLETED.equals(event.eventType())
                || TransferEvent.TRANSFER_FAILED.equals(event.eventType())) {
            transferService.applyResult(event.transferId(), event.eventType(), event.failureReason());
        }
    }
}
