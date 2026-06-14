package com.securebank.wallet.domain;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A user's wallet. Immutable; balance changes produce a copy via {@link #withBalance}.
 *
 * <p>{@code userId} is the JWT subject (the user's email) so a wallet is resolvable both from the
 * {@code USER_REGISTERED} event that creates it and from the access token presented at request time.
 * {@code version} mirrors the persistence optimistic-locking version.
 */
public record Wallet(
        String id,
        String userId,
        BigDecimal balance,
        String currency,
        WalletStatus status,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {

    public static Wallet newWallet(String userId, String currency, Instant now) {
        return new Wallet(null, userId, BigDecimal.ZERO, currency, WalletStatus.ACTIVE, null, now, now);
    }

    public Wallet withBalance(BigDecimal newBalance, Instant updatedAt) {
        return new Wallet(id, userId, newBalance, currency, status, version, createdAt, updatedAt);
    }
}
