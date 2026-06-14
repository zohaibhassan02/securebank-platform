package com.securebank.wallet.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Map;

/**
 * Inbound projection of the {@code auth.events} JSON published by auth-service. Only the fields this
 * service cares about are mapped; the rest are ignored.
 *
 * @param userId   the auth-service user id (Mongo ObjectId hex) — not the wallet key
 * @param metadata for {@code USER_REGISTERED} this carries {@code email}, which is the JWT subject
 *                 and therefore the wallet owner key
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AuthEventMessage(
        String eventId,
        String eventType,
        String userId,
        Map<String, Object> metadata
) {
    public String email() {
        return metadata == null ? null : (String) metadata.get("email");
    }
}
