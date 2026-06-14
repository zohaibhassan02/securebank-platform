package com.securebank.auth.web.dto;

import com.securebank.auth.domain.User;

import java.time.Instant;
import java.util.Set;

public record UserResponse(
        String id,
        String email,
        Set<String> roles,
        String status,
        Instant createdAt,
        Instant lastLoginAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.id() != null ? user.id().toHexString() : null,
                user.email(),
                user.roles(),
                user.status().name(),
                user.createdAt(),
                user.lastLoginAt());
    }
}
