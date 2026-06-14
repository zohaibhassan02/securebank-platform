package com.securebank.auth.web.dto;

import com.securebank.auth.domain.User;

/**
 * Minimal user projection returned by the lookup endpoint — exposes only the id and email so other
 * services can resolve/validate a recipient without leaking roles or account status.
 */
public record UserLookupResponse(String id, String email) {

    public static UserLookupResponse from(User user) {
        return new UserLookupResponse(user.id() != null ? user.id().toHexString() : null, user.email());
    }
}
