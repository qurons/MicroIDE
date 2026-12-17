package com.microide.backend.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.microide.backend.audit.AuditLogger;
import com.microide.backend.storage.InMemoryObjectStorage;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Production auth lifecycle tests: PBKDF2 registration, password login, cloud profile read/update,
 * duplicate conflict (409), weak password rejection (400), and prod lockout of legacy /auth/token (403).
 */
class UserAuthLifecycleTest {

    private final ObjectMapper json = new ObjectMapper();
    private TokenService tokens;
    private InMemoryObjectStorage storage;
    private MockMvc prodMvc;

    @BeforeEach
    void setUp() {
        tokens = new TokenService("prod-test-secret-0123456789abcdef", 300, 3600);
        storage = new InMemoryObjectStorage();
        AuthService authService = new AuthService(
                new InMemoryUserAccountRepository(),
                tokens,
                new PasswordHasher(10_000),
                storage);
        AuthController prodController = new AuthController(tokens, authService, new AuditLogger(), false);
        prodMvc = MockMvcBuilders.standaloneSetup(prodController)
                .setControllerAdvice(new AuthApiAdvice())
                .addFilters(new AuthFilter(tokens))
                .build();
    }

    @Test
    void passwordHasherUsesUniqueSaltsAndConstantTimeVerify() {
        PasswordHasher hasher = new PasswordHasher(10_000);
        String h1 = hasher.hash("SuperSecret#2026");
        String h2 = hasher.hash("SuperSecret#2026");
        assertNotEquals(h1, h2);
        assertTrue(hasher.verify("SuperSecret#2026", h1));
        assertFalse(hasher.verify("WrongPassword!", h1));
    }

    @Test
    void registerLoginProfileUpdateAndDuplicateConflict() throws Exception {
        // 1. Register new user
        MvcResult reg = prodMvc.perform(post("/api/v1/auth/register")
                        .contentType("application/json")
                        .content("""
                                {
                                  "email": "aziz@microide.uz",
                                  "password": "StrongPassword!1",
                                  "displayName": "Azizbek Dev",
                                  "username": "aziz_iot"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.profile.email").value("aziz@microide.uz"))
                .andExpect(jsonPath("$.profile.username").value("aziz_iot"))
                .andExpect(jsonPath("$.profile.displayName").value("Azizbek Dev"))
                .andReturn();

        JsonNode regBody = json.readTree(reg.getResponse().getContentAsString());
        String accessToken = regBody.get("accessToken").asString();
        String refreshToken = regBody.get("refreshToken").asString();
        String userId = regBody.get("profile").get("id").asString();
        storage.put(userId, "builds/b1/firmware.bin", new byte[] {1, 2, 3}, null, Duration.ofDays(1));
        assertTrue(storage.exists(userId, "builds/b1/firmware.bin"));

        // 2. Duplicate registration returns 409 Conflict
        prodMvc.perform(post("/api/v1/auth/register")
                        .contentType("application/json")
                        .content("""
                                {
                                  "email": "AZIZ@microide.uz",
                                  "password": "StrongPassword!1",
                                  "displayName": "Duplicate",
                                  "username": "other_handle"
                                }
                                """))
                .andExpect(status().isConflict());

        // 3. Login by @username with valid password returns 200
        prodMvc.perform(post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content("{\"emailOrUsername\":\"@aziz_iot\",\"password\":\"StrongPassword!1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.profile.displayName").value("Azizbek Dev"));

        // 4. Wrong password returns 401
        prodMvc.perform(post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content("{\"emailOrUsername\":\"aziz@microide.uz\",\"password\":\"WrongPass123\"}"))
                .andExpect(status().isUnauthorized());

        // 5. Profile endpoint requires auth (401) and updates profile when authenticated (200)
        prodMvc.perform(get("/api/v1/auth/profile")).andExpect(status().isUnauthorized());
        prodMvc.perform(put("/api/v1/auth/profile")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType("application/json")
                        .content("""
                                {
                                  "displayName": "Azizbek Robotics",
                                  "username": "aziz_iot",
                                  "roleTitle": "Lead Embedded Engineer",
                                  "organization": "Tashkent Robotics",
                                  "avatarColorIndex": 2
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Azizbek Robotics"))
                .andExpect(jsonPath("$.organization").value("Tashkent Robotics"))
                .andExpect(jsonPath("$.avatarColorIndex").value(2));

        // 6. Self-service account deletion removes user permanently, purges S3 objects, and blocks refresh (P1-10)
        prodMvc.perform(delete("/api/v1/auth/account")).andExpect(status().isUnauthorized());
        prodMvc.perform(delete("/api/v1/auth/account").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isNoContent());
        assertFalse(storage.exists(userId, "builds/b1/firmware.bin"), "Owned S3 objects must be purged on account deletion");
        prodMvc.perform(post("/api/v1/auth/refresh")
                        .contentType("application/json")
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isUnauthorized());
        prodMvc.perform(post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content("{\"emailOrUsername\":\"aziz@microide.uz\",\"password\":\"StrongPassword!1\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void weakPasswordRejectedWith400AndDevTokenLockedInProdWith403() throws Exception {
        prodMvc.perform(post("/api/v1/auth/register")
                        .contentType("application/json")
                        .content("{\"email\":\"short@microide.uz\",\"password\":\"12345\",\"displayName\":\"Short\"}"))
                .andExpect(status().isBadRequest());

        prodMvc.perform(post("/api/v1/auth/token")
                        .contentType("application/json")
                        .content("{\"userId\":\"attacker\",\"roles\":[\"ADMIN\"]}"))
                .andExpect(status().isForbidden());
    }
}
