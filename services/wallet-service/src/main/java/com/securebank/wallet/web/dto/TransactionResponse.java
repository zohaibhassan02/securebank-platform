package com.securebank.wallet.web.dto;

import com.securebank.wallet.domain.WalletTransaction;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionResponse(
        String id,
        String type,
        BigDecimal amount,
        String description,
        Instant createdAt
) {
    public static TransactionResponse from(WalletTransaction txn) {
        return new TransactionResponse(
                txn.id(),
                txn.type().name(),
                txn.amount(),
                txn.description(),
                txn.createdAt());
    }
}
