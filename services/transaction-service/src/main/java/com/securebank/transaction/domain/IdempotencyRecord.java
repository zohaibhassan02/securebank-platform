package com.securebank.transaction.domain;

import java.time.Instant;

/**
 * Maps a client-supplied {@code Idempotency-Key} to the transfer it created, so a retried request
 * returns the same transfer instead of creating a duplicate. Scoped by {@code userId} so two users
 * can independently use the same key value.
 */
public record IdempotencyRecord(
        String id,
        String idempotencyKey,
        String userId,
        String transferId,
        Instant createdAt
) {
    public static IdempotencyRecord of(String idempotencyKey, String userId, String transferId, Instant createdAt) {
        return new IdempotencyRecord(null, idempotencyKey, userId, transferId, createdAt);
    }
}
