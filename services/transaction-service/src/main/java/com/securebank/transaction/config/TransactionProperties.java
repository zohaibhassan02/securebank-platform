package com.securebank.transaction.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Externalized configuration bound from {@code securebank.transaction.*}.
 *
 * @param authServiceBaseUri base URI of auth-service for the recipient lookup
 * @param lookupTimeout      response timeout for the recipient lookup call
 */
@ConfigurationProperties(prefix = "securebank.transaction")
public record TransactionProperties(
        @DefaultValue("http://localhost:9000") String authServiceBaseUri,
        @DefaultValue("5s") Duration lookupTimeout
) {
}
