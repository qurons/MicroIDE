package com.microide.backend.auth;

import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;

/** PostgreSQL JDBC {@link RefreshTokenStore} backed by {@code revoked_refresh_token} ({@code V7__users.sql}). */
public class JdbcRefreshTokenStore implements RefreshTokenStore {

    private final JdbcTemplate jdbc;

    public JdbcRefreshTokenStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean isRevoked(String jti) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM revoked_refresh_token WHERE jti = ?",
                Integer.class,
                jti);
        return count != null && count > 0;
    }

    @Override
    public void revoke(String jti, Instant expiresAt) {
        jdbc.update(
                """
                INSERT INTO revoked_refresh_token (jti, expires_at)
                VALUES (?, ?)
                ON CONFLICT (jti) DO NOTHING
                """,
                jti,
                Timestamp.from(expiresAt));
    }
}
