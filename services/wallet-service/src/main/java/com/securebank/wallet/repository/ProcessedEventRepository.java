package com.securebank.wallet.repository;

import com.securebank.wallet.persistence.ProcessedEventDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ProcessedEventRepository extends MongoRepository<ProcessedEventDocument, String> {

    boolean existsByEventId(String eventId);
}
