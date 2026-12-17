package com.microide.backend.auth;

import com.microide.backend.storage.ObjectStorage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Wires authentication components (MI-103): production PBKDF2 user accounts + PostgreSQL-backed
 * revoked refresh tokens (when a DataSource is active), HS256 JWT issuance/verification, and optional
 * OIDC RS256 JWKS verification when {@code microide.auth.oidc-jwks-url} is set.
 */
@Configuration
public class AuthConfiguration {

    @Bean
    PasswordHasher passwordHasher() {
        return new PasswordHasher();
    }

    @Bean
    UserAccountRepository userAccountRepository(ObjectProvider<JdbcTemplate> jdbcProvider) {
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        return jdbc != null ? new JdbcUserAccountRepository(jdbc) : new InMemoryUserAccountRepository();
    }

    @Bean
    RefreshTokenStore refreshTokenStore(ObjectProvider<JdbcTemplate> jdbcProvider) {
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        return jdbc != null ? new JdbcRefreshTokenStore(jdbc) : new InMemoryRefreshTokenStore();
    }

    @Bean
    TokenService tokenService(
            @Value("${microide.auth.jwt-secret:dev-only-secret-change-me-0123456789abcdef}") String secret,
            @Value("${microide.auth.access-ttl-seconds:300}") long accessTtlSeconds,
            @Value("${microide.auth.refresh-ttl-seconds:1209600}") long refreshTtlSeconds,
            @Value("${microide.auth.oidc-jwks-url:}") String oidcJwksUrl,
            @Value("${microide.auth.oidc-issuer:}") String oidcIssuer,
            @Value("${microide.auth.oidc-audience:}") String oidcAudience,
            RefreshTokenStore refreshTokenStore) {
        OidcJwksVerifier oidc = (oidcJwksUrl != null && !oidcJwksUrl.isBlank())
                ? new OidcJwksVerifier(oidcJwksUrl, oidcIssuer, oidcAudience)
                : null;
        return new TokenService(secret, accessTtlSeconds, refreshTtlSeconds, oidc, refreshTokenStore);
    }

    @Bean
    AuthService authService(
            UserAccountRepository users,
            TokenService tokens,
            PasswordHasher hasher,
            ObjectProvider<ObjectStorage> storageProvider) {
        return new AuthService(users, tokens, hasher, storageProvider.getIfAvailable());
    }

    @Bean
    AuthFilter authFilter(TokenService tokens) {
        return new AuthFilter(tokens);
    }
}
