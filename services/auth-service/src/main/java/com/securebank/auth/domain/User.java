package com.securebank.auth.domain;

import org.bson.types.ObjectId;

import java.time.Instant;
import java.util.Set;

/**
 * A registered end user.
 *
 * <p>Immutable: state transitions (failed-login counting, lockout, password change) produce
 * a copy via the {@code with*} helpers and are persisted by the service layer.
 */
public record User(
        ObjectId id,
        String email,
        String passwordHash,
        Set<String> roles,
        UserStatus status,
        Instant createdAt,
        Instant lastLoginAt,
        int failedLoginAttempts
) {

    public static User newUser(String email, String passwordHash, Set<String> roles, Instant createdAt) {
        return new User(null, email, passwordHash, Set.copyOf(roles), UserStatus.ACTIVE, createdAt, null, 0);
    }

    public User withId(ObjectId newId) {
        return new User(newId, email, passwordHash, roles, status, createdAt, lastLoginAt, failedLoginAttempts);
    }

    public User withPasswordHash(String newPasswordHash) {
        return new User(id, email, newPasswordHash, roles, status, createdAt, lastLoginAt, failedLoginAttempts);
    }

    public User withStatus(UserStatus newStatus) {
        return new User(id, email, passwordHash, roles, newStatus, createdAt, lastLoginAt, failedLoginAttempts);
    }

    public User withLastLoginAt(Instant when) {
        return new User(id, email, passwordHash, roles, status, createdAt, when, failedLoginAttempts);
    }

    public User withFailedLoginAttempts(int attempts) {
        return new User(id, email, passwordHash, roles, status, createdAt, lastLoginAt, attempts);
    }
}
