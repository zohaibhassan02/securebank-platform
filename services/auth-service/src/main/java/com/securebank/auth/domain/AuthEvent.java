package com.securebank.auth.domain;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * An immutable audit record of an authentication-domain occurrence, published to Kafka
 * {@code auth.events} and consumed downstream (e.g. the notification service).
 */
public record AuthEvent(
        String eventId,
        AuthEventType eventType,
        String userId,
        String clientId,
        String ipAddress,
        String userAgent,
        Instant occurredAt,
        Map<String, Object> metadata
) {

    /**
     * Builder-free factory that stamps a random id and the supplied timestamp.
     */
    public static AuthEvent of(AuthEventType type, String userId, String clientId,
                               String ipAddress, String userAgent, Instant occurredAt,
                               Map<String, Object> metadata) {
        return new AuthEvent(
                UUID.randomUUID().toString(),
                type,
                userId,
                clientId,
                ipAddress,
                userAgent,
                occurredAt,
                metadata == null ? Map.of() : Map.copyOf(metadata));
    }
}
