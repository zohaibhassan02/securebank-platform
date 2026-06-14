package com.securebank.auth.domain;

/**
 * Categories of authentication domain events published to the Kafka {@code auth.events} topic.
 */
public enum AuthEventType {
    USER_REGISTERED,
    LOGIN_SUCCESS,
    LOGIN_FAILURE,
    TOKEN_ISSUED,
    TOKEN_REVOKED,
    SUSPICIOUS_ACTIVITY
}
