package com.securebank.transaction.repository;

import com.securebank.transaction.domain.Transfer;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface TransferRepository extends MongoRepository<Transfer, String> {
}
