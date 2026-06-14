package com.securebank.wallet.config;

import com.securebank.wallet.persistence.ProcessedEventDocument;
import com.securebank.wallet.persistence.ProcessedTransferDocument;
import com.securebank.wallet.persistence.WalletDocument;
import com.securebank.wallet.persistence.WalletTransactionDocument;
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
    public ApplicationRunner ensureWalletIndexes(MongoTemplate mongo) {
        return args -> {
            mongo.indexOps(WalletDocument.class)
                    .ensureIndex(new Index().on("userId", Sort.Direction.ASC).unique().named("uk_wallet_userId"));
            mongo.indexOps(WalletTransactionDocument.class)
                    .ensureIndex(new Index().on("walletId", Sort.Direction.ASC).named("ix_txn_walletId"));
            mongo.indexOps(ProcessedEventDocument.class)
                    .ensureIndex(new Index().on("eventId", Sort.Direction.ASC).unique().named("uk_processed_eventId"));
            mongo.indexOps(ProcessedTransferDocument.class)
                    .ensureIndex(new Index().on("transferId", Sort.Direction.ASC).unique().named("uk_processed_transferId"));
            log.info("MongoDB indexes ensured for wallet-service collections");
        };
    }
}
