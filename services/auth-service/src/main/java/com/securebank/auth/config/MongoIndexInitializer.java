package com.securebank.auth.config;

import com.securebank.auth.domain.AuthEvent;
import com.securebank.auth.domain.OAuth2Client;
import com.securebank.auth.domain.RefreshToken;
import com.securebank.auth.domain.SigningKey;
import com.securebank.auth.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;

import org.springframework.data.domain.Sort;

/**
 * Creates indexes programmatically so the {@code domain} records stay free of Spring Data annotations.
 */
@Configuration
public class MongoIndexInitializer {

    private static final Logger log = LoggerFactory.getLogger(MongoIndexInitializer.class);

    @Bean
    public ApplicationRunner ensureIndexes(MongoTemplate mongo) {
        return args -> {
            IndexOperations users = mongo.indexOps(User.class);
            users.ensureIndex(new Index().on("email", Sort.Direction.ASC).unique().named("uk_user_email"));

            IndexOperations clients = mongo.indexOps(OAuth2Client.class);
            clients.ensureIndex(new Index().on("clientId", Sort.Direction.ASC).unique().named("uk_client_clientId"));

            IndexOperations refreshTokens = mongo.indexOps(RefreshToken.class);
            refreshTokens.ensureIndex(new Index().on("tokenHash", Sort.Direction.ASC).unique().named("uk_refresh_tokenHash"));
            refreshTokens.ensureIndex(new Index().on("familyId", Sort.Direction.ASC).named("ix_refresh_familyId"));

            IndexOperations signingKeys = mongo.indexOps(SigningKey.class);
            signingKeys.ensureIndex(new Index().on("kid", Sort.Direction.ASC).unique().named("uk_signingKey_kid"));

            IndexOperations events = mongo.indexOps(AuthEvent.class);
            events.ensureIndex(new Index().on("occurredAt", Sort.Direction.DESC).named("ix_event_occurredAt"));
            events.ensureIndex(new Index().on("userId", Sort.Direction.ASC).named("ix_event_userId"));

            log.info("MongoDB indexes ensured for auth-service collections");
        };
    }
}
