package com.microide.backend.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/** MI-103 production OIDC RS256 JWKS verification tests. */
class OidcJwksVerifierTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final ObjectMapper JSON = new ObjectMapper();

    private static RSAPublicKey publicKey;
    private static RSAPrivateKey privateKey;
    private static String jwksJson;

    @BeforeAll
    static void generateKey() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair pair = gen.generateKeyPair();
        publicKey = (RSAPublicKey) pair.getPublic();
        privateKey = (RSAPrivateKey) pair.getPrivate();

        Map<String, Object> jwk = new LinkedHashMap<>();
        jwk.put("kty", "RSA");
        jwk.put("kid", "key-2026");
        jwk.put("alg", "RS256");
        jwk.put("use", "sig");
        jwk.put("n", unsignedB64(publicKey.getModulus()));
        jwk.put("e", unsignedB64(publicKey.getPublicExponent()));
        jwksJson = JSON.writeValueAsString(Map.of("keys", List.of(jwk)));
    }

    @Test
    void verifiesValidRs256TokenThroughTokenService() throws Exception {
        OidcJwksVerifier verifier = new OidcJwksVerifier(
                () -> jwksJson,
                "https://auth.microide.dev",
                "microide-api",
                Clock.fixed(NOW, ZoneOffset.UTC),
                Duration.ofMinutes(5));
        TokenService service = new TokenService("local-secret", 300, 3600, verifier);

        String jwt = signRs256("key-2026", Map.of(
                "sub", "oidc-user-42",
                "iss", "https://auth.microide.dev",
                "aud", "microide-api",
                "exp", NOW.plusSeconds(600).getEpochSecond(),
                "roles", List.of("USER", "ADMIN")));

        AuthPrincipal principal = service.verify(jwt);
        assertEquals("oidc-user-42", principal.userId());
        assertTrue(principal.roles().contains(Role.USER));
        assertTrue(principal.roles().contains(Role.ADMIN));
    }

    @Test
    void rejectsExpiredTamperedWrongIssuerAudienceAndUnknownKid() throws Exception {
        OidcJwksVerifier verifier = new OidcJwksVerifier(
                () -> jwksJson,
                "https://auth.microide.dev",
                "microide-api",
                Clock.fixed(NOW, ZoneOffset.UTC),
                Duration.ofMinutes(5));

        String expired = signRs256("key-2026", Map.of(
                "sub", "u1",
                "iss", "https://auth.microide.dev",
                "aud", "microide-api",
                "exp", NOW.minusSeconds(10).getEpochSecond()));
        assertThrows(UnauthorizedException.class, () -> verifier.verify(expired));

        String wrongIssuer = signRs256("key-2026", Map.of(
                "sub", "u1",
                "iss", "https://evil.example.com",
                "aud", "microide-api",
                "exp", NOW.plusSeconds(60).getEpochSecond()));
        assertThrows(UnauthorizedException.class, () -> verifier.verify(wrongIssuer));

        String wrongAudience = signRs256("key-2026", Map.of(
                "sub", "u1",
                "iss", "https://auth.microide.dev",
                "aud", "other-service",
                "exp", NOW.plusSeconds(60).getEpochSecond()));
        assertThrows(UnauthorizedException.class, () -> verifier.verify(wrongAudience));

        String unknownKid = signRs256("missing-key", Map.of(
                "sub", "u1",
                "iss", "https://auth.microide.dev",
                "aud", "microide-api",
                "exp", NOW.plusSeconds(60).getEpochSecond()));
        assertThrows(UnauthorizedException.class, () -> verifier.verify(unknownKid));

        String valid = signRs256("key-2026", Map.of(
                "sub", "u1",
                "iss", "https://auth.microide.dev",
                "aud", "microide-api",
                "exp", NOW.plusSeconds(60).getEpochSecond()));
        String tampered = valid.substring(0, valid.length() - 3) + "AAA";
        assertThrows(UnauthorizedException.class, () -> verifier.verify(tampered));
    }

    private static String signRs256(String kid, Map<String, Object> claims) throws Exception {
        String header = b64(JSON.writeValueAsBytes(Map.of("alg", "RS256", "typ", "JWT", "kid", kid)));
        String payload = b64(JSON.writeValueAsBytes(claims));
        String input = header + "." + payload;
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(privateKey);
        sig.update(input.getBytes(StandardCharsets.UTF_8));
        return input + "." + b64(sig.sign());
    }

    private static String unsignedB64(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            byte[] trimmed = new byte[bytes.length - 1];
            System.arraycopy(bytes, 1, trimmed, 0, trimmed.length);
            return b64(trimmed);
        }
        return b64(bytes);
    }

    private static String b64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
