package com.securebank.wallet.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * An event emitted to {@code wallet.events}. {@code amount}/{@code currency} are null for
 * {@code WALLET_CREATED}.
 */
public record WalletEvent(
        String eventId,
        WalletEventType eventType,
        String walletId,
        String userId,
        BigDecimal amount,
        String currency,
        Instant occurredAt
) {
    public static WalletEvent of(WalletEventType type, String walletId, String userId,
                                 BigDecimal amount, String currency, Instant occurredAt) {
        return new WalletEvent(UUID.randomUUID().toString(), type, walletId, userId, amount, currency, occurredAt);
    }
}
