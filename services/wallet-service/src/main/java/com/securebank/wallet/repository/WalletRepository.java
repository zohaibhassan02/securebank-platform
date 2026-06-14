package com.securebank.wallet.repository;

import com.securebank.wallet.persistence.WalletDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface WalletRepository extends MongoRepository<WalletDocument, String> {

    Optional<WalletDocument> findByUserId(String userId);

    boolean existsByUserId(String userId);
}
