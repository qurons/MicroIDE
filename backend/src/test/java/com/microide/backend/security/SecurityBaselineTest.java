package com.microide.backend.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.microide.backend.audit.AuditEvent;
import com.microide.backend.audit.AuditLogger;
import com.microide.backend.auth.AuthFilter;
import com.microide.backend.auth.Role;
import com.microide.backend.auth.TokenService;
import com.microide.backend.build.CreateBuildRequest;
import com.microide.backend.quota.RateLimitFilter;
import com.microide.backend.quota.RateLimiter;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/**
 * MI-151 backend security baseline integration tests: rate limiting (429 + Retry-After), access control
 * (401/404 across endpoints), and audit logging without credential leakage.
 */
@SpringBootTest
class SecurityBaselineTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private TokenService tokens;
    @Autowired
    private AuditLogger auditLogger;
    @Autowired
    private ObjectMapper json;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        auditLogger.clearRecent();
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean(AuthFilter.class), new RateLimitFilter(new RateLimiter(3, Duration.ofMinutes(1))))
                .build();
    }

    @Test
    void rateLimiterWindowEnforcesBurstAndResetsDeterministically() {
        RateLimiter limiter = new RateLimiter(2, Duration.ofSeconds(60));
        Instant t0 = Instant.parse("2026-12-14T10:00:00Z");

        assertTrue(limiter.tryAcquire("user:alice", t0).allowed());
        assertTrue(limiter.tryAcquire("user:alice", t0.plusSeconds(1)).allowed());
        RateLimiter.Decision blocked = limiter.tryAcquire("user:alice", t0.plusSeconds(2));
        assertFalse(blocked.allowed());
        assertEquals(0, blocked.remaining());
        assertTrue(blocked.retryAfterSeconds() >= 58L);

        // Other users remain unaffected
        assertTrue(limiter.tryAcquire("user:bob", t0.plusSeconds(2)).allowed());

        // Window reset restores quota
        assertTrue(limiter.tryAcquire("user:alice", t0.plusSeconds(60)).allowed());
    }

    @Test
    void rateLimitFilterReturns429ProblemDetailsAndRetryAfter() throws Exception {
        String bearer = "Bearer " + tokens.issue("rate-user", Set.of(Role.USER)).accessToken();
        for (int i = 0; i < 3; i++) {
            mvc.perform(get("/api/v1/auth/me").header("Authorization", bearer))
                    .andExpect(status().isOk())
                    .andExpect(header().exists("X-RateLimit-Remaining"));
        }
        mvc.perform(get("/api/v1/auth/me").header("Authorization", bearer))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.type").value("urn:microide:problem:rate_limit_exceeded"))
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void auditEventsRecordedForBuildAndAuthWithoutLeakingTokens() throws Exception {
        String access = tokens.issue("audit-alice", Set.of(Role.USER)).accessToken();
        String bearer = "Bearer " + access;
        String body = json.writeValueAsString(new CreateBuildRequest("arduino:avr:uno", "src/blink.ino"));

        String createdJson = mvc.perform(post("/api/v1/builds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String buildId = json.readTree(createdJson).get("id").asString();

        mvc.perform(post("/api/v1/builds/" + buildId + "/cancel")
                        .header("Authorization", bearer))
                .andExpect(status().isOk());

        List<AuditEvent> events = auditLogger.recentEvents();
        assertTrue(events.stream().anyMatch(e -> "build.create".equals(e.action())
                && "audit-alice".equals(e.actorId()) && buildId.equals(e.resourceId())));
        assertTrue(events.stream().anyMatch(e -> "build.cancel".equals(e.action())
                && "audit-alice".equals(e.actorId()) && buildId.equals(e.resourceId())));
        // Tokens must never appear in any audit record
        assertTrue(events.stream().noneMatch(e -> e.toString().contains(access)));
    }

    @Test
    void tamperedTokenRejectedOnProtectedEndpoints() throws Exception {
        String valid = tokens.issue("alice", Set.of(Role.USER)).accessToken();
        String tampered = valid.substring(0, valid.length() - 2) + "xx";
        mvc.perform(get("/api/v1/builds/any-id").header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("urn:microide:problem:unauthorized"));
    }
}
