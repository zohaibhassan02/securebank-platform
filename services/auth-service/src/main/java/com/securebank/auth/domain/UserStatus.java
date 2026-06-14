package com.securebank.auth.domain;

/**
 * Lifecycle state of a {@link User}.
 *
 * <p>{@code PENDING_VERIFICATION} is reachable but email verification is intentionally
 * not implemented (out of scope) — users are created {@code ACTIVE} for now.
 */
public enum UserStatus {
    ACTIVE,
    LOCKED,
    PENDING_VERIFICATION
}
