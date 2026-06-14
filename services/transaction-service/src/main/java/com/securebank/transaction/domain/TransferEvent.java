package com.securebank.transaction.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Transfer lifecycle event on {@code transaction.events}. This service publishes
 * {@code TRANSFER_REQUESTED} and consumes {@code TRANSFER_COMPLETED}/{@code TRANSFER_FAILED}.
 * The JSON contract is mirrored in wallet-service.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TransferEvent(
        String eventId,
        String eventType,
        String transferId,
        String fromUserId,
        String toUserId,
        BigDecimal amount,
        String currency,
        String failureReason,
        Instant occurredAt
) {
    public static final String TRANSFER_REQUESTED = "TRANSFER_REQUESTED";
    public static final String TRANSFER_COMPLETED = "TRANSFER_COMPLETED";
    public static final String TRANSFER_FAILED = "TRANSFER_FAILED";

    public static TransferEvent requested(Transfer transfer, Instant occurredAt) {
        return new TransferEvent(UUID.randomUUID().toString(), TRANSFER_REQUESTED, transfer.id(),
                transfer.fromUserId(), transfer.toUserId(), transfer.amount(), transfer.currency(), null, occurredAt);
    }
}
