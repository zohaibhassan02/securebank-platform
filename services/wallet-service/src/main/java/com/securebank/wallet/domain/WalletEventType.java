package com.securebank.wallet.domain;

/**
 * Event types published by this service to the Kafka {@code wallet.events} topic.
 */
public enum WalletEventType {
    WALLET_CREATED,
    FUNDS_DEPOSITED,
    FUNDS_WITHDRAWN
}
