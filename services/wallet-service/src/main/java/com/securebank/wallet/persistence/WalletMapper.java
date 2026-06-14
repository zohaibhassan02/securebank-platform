package com.securebank.wallet.persistence;

import com.securebank.wallet.domain.Wallet;
import com.securebank.wallet.domain.WalletTransaction;

/**
 * Maps between the pure {@code domain} records and the annotated persistence documents.
 */
public final class WalletMapper {

    private WalletMapper() {
    }

    public static Wallet toDomain(WalletDocument doc) {
        return new Wallet(
                doc.getId(),
                doc.getUserId(),
                doc.getBalance(),
                doc.getCurrency(),
                doc.getStatus(),
                doc.getVersion(),
                doc.getCreatedAt(),
                doc.getUpdatedAt());
    }

    public static WalletDocument toDocument(Wallet wallet) {
        WalletDocument doc = new WalletDocument();
        doc.setId(wallet.id());
        doc.setUserId(wallet.userId());
        doc.setBalance(wallet.balance());
        doc.setCurrency(wallet.currency());
        doc.setStatus(wallet.status());
        doc.setVersion(wallet.version());
        doc.setCreatedAt(wallet.createdAt());
        doc.setUpdatedAt(wallet.updatedAt());
        return doc;
    }

    public static WalletTransaction toDomain(WalletTransactionDocument doc) {
        return new WalletTransaction(
                doc.getId(),
                doc.getWalletId(),
                doc.getType(),
                doc.getAmount(),
                doc.getDescription(),
                doc.getCreatedAt());
    }

    public static WalletTransactionDocument toDocument(WalletTransaction txn) {
        WalletTransactionDocument doc = new WalletTransactionDocument();
        doc.setId(txn.id());
        doc.setWalletId(txn.walletId());
        doc.setType(txn.type());
        doc.setAmount(txn.amount());
        doc.setDescription(txn.description());
        doc.setCreatedAt(txn.createdAt());
        return doc;
    }
}
