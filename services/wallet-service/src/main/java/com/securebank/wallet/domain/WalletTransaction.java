package com.securebank.wallet.domain;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * An immutable ledger entry recording a single credit or debit against a wallet.
 */
public record WalletTransaction(
        String id,
        String walletId,
        TransactionType type,
        BigDecimal amount,
        String description,
        Instant createdAt
) {
    public static WalletTransaction of(String walletId, TransactionType type, BigDecimal amount,
                                       String description, Instant createdAt) {
        return new WalletTransaction(null, walletId, type, amount, description, createdAt);
    }
}
