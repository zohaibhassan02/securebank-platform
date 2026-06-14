package com.securebank.wallet.web.dto;

import com.securebank.wallet.domain.Wallet;

import java.math.BigDecimal;
import java.time.Instant;

public record WalletResponse(
        String id,
        String userId,
        BigDecimal balance,
        String currency,
        String status,
        Instant createdAt,
        Instant updatedAt
) {
    public static WalletResponse from(Wallet wallet) {
        return new WalletResponse(
                wallet.id(),
                wallet.userId(),
                wallet.balance(),
                wallet.currency(),
                wallet.status().name(),
                wallet.createdAt(),
                wallet.updatedAt());
    }
}
