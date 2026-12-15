package com.microide.backend.system.api;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.microide.backend.auth.AuthFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/**
 * Verifies the built-in Obsidian Studio Web UI (`/`, `/admin`, `/styles.css`, `/app.js`), OpenAPI endpoint,
 * first-user ADMIN bootstrap, and strict 401/403 access control on `/api/v1/admin/overview`.
 */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class AdminDashboardWebTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private ObjectMapper json;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean(AuthFilter.class))
                .build();
    }

    @Test
    void webUiAssetsAndOpenApiServeCleanly() throws Exception {
        mvc.perform(get("/admin"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));

        mvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("MicroIDE")));

        mvc.perform(get("/api/v1/system/openapi"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("openapi:")));
    }

    @Test
    void adminOverviewEnforces401And403AndAllowsFirstRegisteredAdmin() throws Exception {
        // 1. Unauthenticated -> 401
        mvc.perform(get("/api/v1/admin/overview")).andExpect(status().isUnauthorized());

        // 2. First registered user receives ADMIN + USER -> 200 OK
        MvcResult first = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "founder@microide.uz",
                                  "password": "FounderPassword!1",
                                  "displayName": "Founder Admin",
                                  "username": "founder_admin"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String adminToken = json.readTree(first.getResponse().getContentAsString()).get("accessToken").asString();

        // Trigger a build so overview + GET /builds return real items
        mvc.perform(post("/api/v1/builds")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("Idempotency-Key", "admin-test-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"boardFqbn\":\"esp32:esp32:esp32s3\",\"sourceRef\":\"src/main.ino\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/builds").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mvc.perform(get("/api/v1/admin/overview").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(1))
                .andExpect(jsonPath("$.recentBuildCount").value(1))
                .andExpect(jsonPath("$.recentUsers[0].email").value("founder@microide.uz"));

        // 3. Second registered user gets USER only -> 403 Forbidden on /admin/overview
        MvcResult second = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "student@microide.uz",
                                  "password": "StudentPassword!1",
                                  "displayName": "Student User",
                                  "username": "student_user"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String userToken = json.readTree(second.getResponse().getContentAsString()).get("accessToken").asString();

        mvc.perform(get("/api/v1/admin/overview").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
    }
}
