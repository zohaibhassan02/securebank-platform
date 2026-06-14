package com.securebank.transaction.domain;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A peer-to-peer transfer. {@code fromUserId}/{@code toUserId} are the participants' wallet keys
 * (their emails / JWT subjects). Immutable; status transitions produce a copy.
 */
public record Transfer(
        String id,
        String fromUserId,
        String toUserId,
        BigDecimal amount,
        String currency,
        TransferStatus status,
        String failureReason,
        Instant initiatedAt,
        Instant completedAt
) {
    public static Transfer pending(String fromUserId, String toUserId, BigDecimal amount,
                                   String currency, Instant initiatedAt) {
        return new Transfer(null, fromUserId, toUserId, amount, currency,
                TransferStatus.PENDING, null, initiatedAt, null);
    }

    public Transfer completed(Instant completedAt) {
        return new Transfer(id, fromUserId, toUserId, amount, currency,
                TransferStatus.COMPLETED, null, initiatedAt, completedAt);
    }

    public Transfer failed(String reason, Instant completedAt) {
        return new Transfer(id, fromUserId, toUserId, amount, currency,
                TransferStatus.FAILED, reason, initiatedAt, completedAt);
    }
}
