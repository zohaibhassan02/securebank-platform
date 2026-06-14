package com.securebank.wallet.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Shared shape of the transfer lifecycle events on {@code transaction.events}. This service consumes
 * {@code TRANSFER_REQUESTED} and produces {@code TRANSFER_COMPLETED}/{@code TRANSFER_FAILED}.
 *
 * <p>The same JSON contract is defined independently in transaction-service — in production this
 * would be a shared schema (e.g. Avro + a schema registry).
 *
 * @param fromUserId sender's wallet key (email)
 * @param toUserId   recipient's wallet key (email)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TransferEventMessage(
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
    public static TransferEventMessage result(String eventType, TransferEventMessage request,
                                              String failureReason, Instant occurredAt) {
        return new TransferEventMessage(
                UUID.randomUUID().toString(),
                eventType,
                request.transferId(),
                request.fromUserId(),
                request.toUserId(),
                request.amount(),
                request.currency(),
                failureReason,
                occurredAt);
    }
}
