package com.securebank.transaction.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.securebank.transaction.domain.Transfer;

import java.math.BigDecimal;
import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record TransferResponse(
        String id,
        String fromUserId,
        String toUserId,
        BigDecimal amount,
        String currency,
        String status,
        String failureReason,
        Instant initiatedAt,
        Instant completedAt
) {
    public static TransferResponse from(Transfer transfer) {
        return new TransferResponse(
                transfer.id(),
                transfer.fromUserId(),
                transfer.toUserId(),
                transfer.amount(),
                transfer.currency(),
                transfer.status().name(),
                transfer.failureReason(),
                transfer.initiatedAt(),
                transfer.completedAt());
    }
}
