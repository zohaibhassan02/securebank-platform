package com.securebank.wallet.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Externalized configuration bound from {@code securebank.wallet.*}.
 *
 * @param baseCurrency            currency assigned to wallets created from {@code USER_REGISTERED}
 * @param optimisticRetryAttempts how many times a balance update retries on an optimistic-lock clash
 */
@ConfigurationProperties(prefix = "securebank.wallet")
public record WalletProperties(
        @DefaultValue("USD") String baseCurrency,
        @DefaultValue("3") int optimisticRetryAttempts
) {
}
