package com.securebank.wallet.repository;

import com.securebank.wallet.persistence.WalletTransactionDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface WalletTransactionRepository extends MongoRepository<WalletTransactionDocument, String> {

    Page<WalletTransactionDocument> findByWalletId(String walletId, Pageable pageable);
}
