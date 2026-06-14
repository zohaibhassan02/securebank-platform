package com.securebank.auth.security;

import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;

/**
 * Hook invoked whenever an authorization is persisted, so the refresh-token security ledger can
 * record newly issued tokens and mark rotated predecessors as used. Implemented by the service layer;
 * referenced here as an interface to keep the persistence service decoupled from business logic.
 */
public interface RefreshTokenLedger {

    /**
     * Reconcile the ledger with the refresh token (if any) carried by the given authorization.
     * Idempotent: a token already recorded is ignored.
     */
    void recordIssuance(OAuth2Authorization authorization);
}
