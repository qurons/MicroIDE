package com.microide.backend.auth;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Production OIDC RS256 JWKS verifier (MI-103).
 *
 * <p>Validates RS256 JWTs signed by a managed OIDC identity provider (Auth0, Google, Keycloak, Cognito)
 * against its RFC 7517 JWKS public keys using pure JDK JCA ({@code SHA256withRSA}), enforcing signature,
 * {@code kid} lookup, {@code exp}, {@code iss}, and {@code aud} claims.
 */
public class OidcJwksVerifier {

    private static final Duration DEFAULT_CACHE_TTL = Duration.ofMinutes(10);

    private final Supplier<String> jwksSupplier;
    private final String expectedIssuer;
    private final String expectedAudience;
    private final Clock clock;
    private final Duration cacheTtl;
    private final ObjectMapper json = new ObjectMapper();

    private volatile Map<String, PublicKey> cachedKeys = Map.of();
    private volatile Instant cacheExpiresAt = Instant.EPOCH;

    public OidcJwksVerifier(
            String jwksUri,
            String expectedIssuer,
            String expectedAudience) {
        this(httpFetcher(jwksUri), expectedIssuer, expectedAudience, Clock.systemUTC(), DEFAULT_CACHE_TTL);
    }

    public OidcJwksVerifier(
            Supplier<String> jwksSupplier,
            String expectedIssuer,
            String expectedAudience,
            Clock clock,
            Duration cacheTtl) {
        this.jwksSupplier = jwksSupplier;
        this.expectedIssuer = expectedIssuer;
        this.expectedAudience = expectedAudience;
        this.clock = clock;
        this.cacheTtl = cacheTtl;
    }

    @SuppressWarnings("unchecked")
    public AuthPrincipal verify(String token) {
        String[] parts = token == null ? new String[0] : token.split("\\.");
        if (parts.length != 3) {
            throw new UnauthorizedException("malformed OIDC token");
        }
        Map<String, Object> header = decodeJsonMap(parts[0], "unreadable JWT header");
        if (!"RS256".equals(header.get("alg"))) {
            throw new UnauthorizedException("unsupported OIDC alg: " + header.get("alg"));
        }
        String kid = header.get("kid") instanceof String s ? s : null;
        PublicKey key = resolveKey(kid);
        if (key == null) {
            throw new UnauthorizedException("unknown signing key kid=" + kid);
        }

        verifyRsaSignature(parts[0] + "." + parts[1], parts[2], key);

        Map<String, Object> claims = decodeJsonMap(parts[1], "unreadable OIDC claims");
        long nowSec = clock.instant().getEpochSecond();

        Object exp = claims.get("exp");
        if (!(exp instanceof Number) || ((Number) exp).longValue() < nowSec) {
            throw new UnauthorizedException("OIDC token expired");
        }
        Object nbf = claims.get("nbf");
        if (nbf instanceof Number && ((Number) nbf).longValue() > nowSec) {
            throw new UnauthorizedException("OIDC token not yet valid");
        }
        if (expectedIssuer != null && !expectedIssuer.isBlank()) {
            if (!expectedIssuer.equals(claims.get("iss"))) {
                throw new UnauthorizedException("OIDC issuer mismatch");
            }
        }
        if (expectedAudience != null && !expectedAudience.isBlank()) {
            if (!audienceMatches(claims.get("aud"), expectedAudience)) {
                throw new UnauthorizedException("OIDC audience mismatch");
            }
        }
        String sub = claims.get("sub") instanceof String s && !s.isBlank() ? s : null;
        if (sub == null) {
            throw new UnauthorizedException("OIDC token missing sub");
        }

        Set<Role> roles = EnumSet.noneOf(Role.class);
        Object rawRoles = claims.get("roles");
        if (rawRoles instanceof List<?> list) {
            for (Object r : list) {
                try {
                    roles.add(Role.valueOf(String.valueOf(r).toUpperCase()));
                } catch (IllegalArgumentException ignored) {
                    // Ignore unknown external role claims
                }
            }
        }
        if (roles.isEmpty()) {
            roles.add(Role.USER);
        }
        return new AuthPrincipal(sub, roles);
    }

    private PublicKey resolveKey(String kid) {
        Instant now = clock.instant();
        if (now.isAfter(cacheExpiresAt) || cachedKeys.isEmpty()) {
            refreshKeys(now);
        }
        PublicKey found = lookup(cachedKeys, kid);
        if (found == null) {
            // Key rotation path: refresh once on unknown kid
            refreshKeys(now);
            found = lookup(cachedKeys, kid);
        }
        return found;
    }

    private static PublicKey lookup(Map<String, PublicKey> keys, String kid) {
        if (kid != null) {
            return keys.get(kid);
        }
        return keys.size() == 1 ? keys.values().iterator().next() : null;
    }

    private synchronized void refreshKeys(Instant now) {
        String raw = jwksSupplier.get();
        Map<String, PublicKey> parsed = parseJwks(raw);
        this.cachedKeys = Map.copyOf(parsed);
        this.cacheExpiresAt = now.plus(cacheTtl);
    }

    private Map<String, PublicKey> parseJwks(String rawJson) {
        try {
            JsonNode root = json.readTree(rawJson);
            JsonNode keysNode = root.get("keys");
            if (keysNode == null || !keysNode.isArray()) {
                throw new UnauthorizedException("invalid JWKS payload");
            }
            Map<String, PublicKey> out = new HashMap<>();
            KeyFactory kf = KeyFactory.getInstance("RSA");
            for (JsonNode entry : keysNode) {
                if (!"RSA".equals(entry.path("kty").asString())) {
                    continue;
                }
                String kid = entry.path("kid").asString("");
                String nB64 = entry.path("n").asString("");
                String eB64 = entry.path("e").asString("");
                if (nB64.isEmpty() || eB64.isEmpty()) {
                    continue;
                }
                BigInteger n = new BigInteger(1, Base64.getUrlDecoder().decode(nB64));
                BigInteger e = new BigInteger(1, Base64.getUrlDecoder().decode(eB64));
                PublicKey pub = kf.generatePublic(new RSAPublicKeySpec(n, e));
                out.put(kid, pub);
            }
            return out;
        } catch (UnauthorizedException e) {
            throw e;
        } catch (Exception e) {
            throw new UnauthorizedException("failed to parse JWKS");
        }
    }

    private static void verifyRsaSignature(String signingInput, String signatureB64, PublicKey key) {
        try {
            byte[] sigBytes = Base64.getUrlDecoder().decode(signatureB64);
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initVerify(key);
            sig.update(signingInput.getBytes(StandardCharsets.UTF_8));
            if (!sig.verify(sigBytes)) {
                throw new UnauthorizedException("invalid OIDC RSA signature");
            }
        } catch (UnauthorizedException e) {
            throw e;
        } catch (Exception e) {
            throw new UnauthorizedException("OIDC signature verification failed");
        }
    }

    private static boolean audienceMatches(Object audClaim, String expected) {
        if (audClaim instanceof String s) {
            return expected.equals(s);
        }
        if (audClaim instanceof List<?> list) {
            for (Object item : list) {
                if (expected.equals(String.valueOf(item))) {
                    return true;
                }
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> decodeJsonMap(String b64Url, String errorMsg) {
        try {
            return json.readValue(Base64.getUrlDecoder().decode(b64Url), Map.class);
        } catch (RuntimeException e) {
            throw new UnauthorizedException(errorMsg);
        }
    }

    private static Supplier<String> httpFetcher(String jwksUri) {
        URI uri = URI.create(jwksUri);
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        return () -> {
            try {
                HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5)).GET().build();
                HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() != 200) {
                    throw new UnauthorizedException("JWKS endpoint returned HTTP " + res.statusCode());
                }
                return res.body();
            } catch (UnauthorizedException e) {
                throw e;
            } catch (Exception e) {
                throw new UnauthorizedException("JWKS endpoint unreachable");
            }
        };
    }
}
