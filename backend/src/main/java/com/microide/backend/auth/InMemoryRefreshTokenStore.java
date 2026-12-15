package com.microide.backend.auth;

import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory {@link RefreshTokenStore} used in standalone unit tests. */
public class InMemoryRefreshTokenStore implements RefreshTokenStore {

    private final Set<String> revoked = ConcurrentHashMap.newKeySet();

    @Override
    public boolean isRevoked(String jti) {
        return revoked.contains(jti);
    }

    @Override
    public void revoke(String jti, Instant expiresAt) {
        revoked.add(jti);
    }
}
