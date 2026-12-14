package com.microide.backend.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the authentication components (MI-103). The JWT secret and token TTLs come from configuration / a
 * secrets manager (never a committed production value); the default below is a clearly-labelled dev-only
 * placeholder. Production replaces {@link TokenService} verification with a managed OIDC provider's JWKS while
 * keeping the {@link AuthPrincipal}/{@link TokenService} contract.
 */
@Configuration
public class AuthConfiguration {

    @Bean
    TokenService tokenService(
            @Value("${microide.auth.jwt-secret:dev-only-secret-change-me-0123456789abcdef}") String secret,
            @Value("${microide.auth.access-ttl-seconds:300}") long accessTtlSeconds,
            @Value("${microide.auth.refresh-ttl-seconds:1209600}") long refreshTtlSeconds) {
        return new TokenService(secret, accessTtlSeconds, refreshTtlSeconds);
    }

    @Bean
    AuthFilter authFilter(TokenService tokens) {
        return new AuthFilter(tokens);
    }
}
