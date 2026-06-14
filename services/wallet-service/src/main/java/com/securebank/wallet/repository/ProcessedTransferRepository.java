package com.securebank.wallet.repository;

import com.securebank.wallet.persistence.ProcessedTransferDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface ProcessedTransferRepository extends MongoRepository<ProcessedTransferDocument, String> {

    Optional<ProcessedTransferDocument> findByTransferId(String transferId);
}
