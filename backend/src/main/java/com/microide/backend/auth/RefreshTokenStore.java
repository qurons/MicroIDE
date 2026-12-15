package com.microide.backend.auth;

import java.time.Instant;

/** Stores revoked/rotated refresh-token JTIs so single-use rotation survives backend restarts. */
public interface RefreshTokenStore {

    boolean isRevoked(String jti);

    void revoke(String jti, Instant expiresAt);
}
