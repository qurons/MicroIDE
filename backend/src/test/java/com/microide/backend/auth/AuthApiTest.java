package com.microide.backend.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** MI-103 auth API: protected /me (401 without token, 200 with), login/refresh/revoke lifecycle. */
class AuthApiTest {

    private final TokenService tokens = new TokenService("test-secret-key-0123456789abcdef", 60, 3600);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AuthController(tokens))
                .setControllerAdvice(new AuthApiAdvice())
                .addFilters(new AuthFilter(tokens))
                .build();
    }

    @Test
    void meRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void meReturnsPrincipalWithValidToken() throws Exception {
        String access = tokens.issue("alice", Set.of(Role.USER)).accessToken();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("alice"));
    }

    @Test
    void loginIssuesTokenPair() throws Exception {
        mvc.perform(post("/api/v1/auth/token")
                        .contentType("application/json")
                        .content("{\"userId\":\"bob\",\"roles\":[\"USER\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
    }

    @Test
    void refreshRotatesThenRevokeBlocksReuse() throws Exception {
        TokenPair issued = tokens.issue("carol", Set.of(Role.USER));

        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType("application/json")
                        .content("{\"refreshToken\":\"" + issued.refreshToken() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // old refresh token is now single-use (rotated)
        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType("application/json")
                        .content("{\"refreshToken\":\"" + issued.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized());

        // revoke a fresh token, then confirm it cannot be used
        TokenPair another = tokens.issue("carol", Set.of(Role.USER));
        mvc.perform(post("/api/v1/auth/revoke")
                        .contentType("application/json")
                        .content("{\"refreshToken\":\"" + another.refreshToken() + "\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType("application/json")
                        .content("{\"refreshToken\":\"" + another.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidBearerRejected() throws Exception {
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized());
    }
}
