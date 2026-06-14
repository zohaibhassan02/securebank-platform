package com.securebank.transaction.config;

import com.securebank.transaction.domain.IdempotencyRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;

@Configuration
public class MongoIndexInitializer {

    private static final Logger log = LoggerFactory.getLogger(MongoIndexInitializer.class);

    @Bean
    public ApplicationRunner ensureTransferIndexes(MongoTemplate mongo) {
        return args -> {
            // One transfer per (user, idempotency key).
            mongo.indexOps(IdempotencyRecord.class)
                    .ensureIndex(new Index()
                            .on("userId", Sort.Direction.ASC)
                            .on("idempotencyKey", Sort.Direction.ASC)
                            .unique()
                            .named("uk_idempotency_user_key"));
            log.info("MongoDB indexes ensured for transaction-service collections");
        };
    }
}
