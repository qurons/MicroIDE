package com.microide.backend.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import tools.jackson.databind.ObjectMapper;

/**
 * Self-contained JWT token service (MI-103): issues short-lived access + long-lived refresh tokens (HS256),
 * verifies them, rotates refresh tokens (single-use) and supports revocation. This is the PoC issuer; in
 * production the same verification runs against a managed OIDC provider's JWKS (issuer/keys are config, the
 * {@link AuthPrincipal}/{@link TokenPair} contract is unchanged).
 */
public class TokenService {

    private final byte[] secret;
    private final long accessTtlSeconds;
    private final long refreshTtlSeconds;
    private final OidcJwksVerifier oidcVerifier;
    private final RefreshTokenStore refreshStore;
    private final ObjectMapper json = new ObjectMapper();

    public TokenService(String secret, long accessTtlSeconds, long refreshTtlSeconds) {
        this(secret, accessTtlSeconds, refreshTtlSeconds, null, new InMemoryRefreshTokenStore());
    }

    public TokenService(
            String secret,
            long accessTtlSeconds,
            long refreshTtlSeconds,
            OidcJwksVerifier oidcVerifier) {
        this(secret, accessTtlSeconds, refreshTtlSeconds, oidcVerifier, new InMemoryRefreshTokenStore());
    }

    public TokenService(
            String secret,
            long accessTtlSeconds,
            long refreshTtlSeconds,
            OidcJwksVerifier oidcVerifier,
            RefreshTokenStore refreshStore) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.accessTtlSeconds = accessTtlSeconds;
        this.refreshTtlSeconds = refreshTtlSeconds;
        this.oidcVerifier = oidcVerifier;
        this.refreshStore = refreshStore;
    }

    public TokenPair issue(String userId, Set<Role> roles) {
        long now = Instant.now().getEpochSecond();
        // A unique jti per token makes each issued token distinct (rotation is observable) and enables revocation.
        String accessJti = UUID.randomUUID().toString();
        String access = sign(claims(userId, roles, "access", now, now + accessTtlSeconds, accessJti));
        String refreshJti = UUID.randomUUID().toString();
        String refresh = sign(claims(userId, roles, "refresh", now, now + refreshTtlSeconds, refreshJti));
        return new TokenPair(access, refresh, accessTtlSeconds);
    }

    public AuthPrincipal verify(String token) {
        if (oidcVerifier != null && isRs256(token)) {
            return oidcVerifier.verify(token);
        }
        Map<String, Object> c = verifyClaims(token);
        if (!"access".equals(c.get("type"))) {
            throw new UnauthorizedException("not an access token");
        }
        return principalFrom(c);
    }

    @SuppressWarnings("unchecked")
    private boolean isRs256(String token) {
        if (token == null) {
            return false;
        }
        int dot = token.indexOf('.');
        if (dot <= 0) {
            return false;
        }
        try {
            Map<String, Object> header = json.readValue(base64UrlDecode(token.substring(0, dot)), Map.class);
            return "RS256".equals(header.get("alg"));
        } catch (RuntimeException e) {
            return false;
        }
    }

    public TokenPair refresh(String refreshToken) {
        return refresh(refreshToken, null);
    }

    public TokenPair refresh(String refreshToken, Predicate<String> accountActive) {
        Map<String, Object> c = verifyClaims(refreshToken);
        if (!"refresh".equals(c.get("type"))) {
            throw new UnauthorizedException("not a refresh token");
        }
        String jti = (String) c.get("jti");
        if (jti == null || refreshStore.isRevoked(jti)) {
            throw new UnauthorizedException("refresh token revoked or replayed");
        }
        long expSec = ((Number) c.get("exp")).longValue();
        AuthPrincipal principal = principalFrom(c);
        refreshStore.revoke(jti, Instant.ofEpochSecond(expSec)); // rotation: the presented refresh token is now single-use
        if (accountActive != null && !accountActive.test(principal.userId())) {
            throw new UnauthorizedException("account no longer exists");
        }
        return issue(principal.userId(), principal.roles());
    }

    public void revoke(String refreshToken) {
        Map<String, Object> c = verifyClaims(refreshToken);
        String jti = (String) c.get("jti");
        if (jti != null) {
            long expSec = ((Number) c.get("exp")).longValue();
            refreshStore.revoke(jti, Instant.ofEpochSecond(expSec));
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> verifyClaims(String token) {
        String[] parts = token == null ? new String[0] : token.split("\\.");
        if (parts.length != 3) {
            throw new UnauthorizedException("malformed token");
        }
        String expectedSig = base64Url(hmac(parts[0] + "." + parts[1]));
        if (!MessageDigest.isEqual(expectedSig.getBytes(StandardCharsets.UTF_8), parts[2].getBytes(StandardCharsets.UTF_8))) {
            throw new UnauthorizedException("bad signature");
        }
        Map<String, Object> claims;
        try {
            claims = json.readValue(base64UrlDecode(parts[1]), Map.class);
        } catch (RuntimeException e) {
            throw new UnauthorizedException("unreadable claims");
        }
        Object exp = claims.get("exp");
        if (!(exp instanceof Number) || ((Number) exp).longValue() < Instant.now().getEpochSecond()) {
            throw new UnauthorizedException("expired");
        }
        return claims;
    }

    private Map<String, Object> claims(String userId, Set<Role> roles, String type, long iat, long exp, String jti) {
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", userId);
        claims.put("roles", roles.stream().map(Enum::name).toList());
        claims.put("type", type);
        claims.put("iat", iat);
        claims.put("exp", exp);
        if (jti != null) {
            claims.put("jti", jti);
        }
        return claims;
    }

    @SuppressWarnings("unchecked")
    private AuthPrincipal principalFrom(Map<String, Object> claims) {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        Object raw = claims.get("roles");
        if (raw instanceof List<?> list) {
            for (Object r : list) {
                roles.add(Role.valueOf(String.valueOf(r)));
            }
        }
        return new AuthPrincipal((String) claims.get("sub"), roles);
    }

    private String sign(Map<String, Object> claims) {
        String header = base64Url(json.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")));
        String payload = base64Url(json.writeValueAsBytes(claims));
        String signingInput = header + "." + payload;
        return signingInput + "." + base64Url(hmac(signingInput));
    }

    private byte[] hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC failure", e);
        }
    }

    private static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static byte[] base64UrlDecode(String value) {
        return Base64.getUrlDecoder().decode(value);
    }
}
