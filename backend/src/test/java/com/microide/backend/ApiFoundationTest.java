package com.microide.backend;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.microide.backend.shared.web.CorrelationIdFilter;
import com.microide.backend.shared.web.CorrelationIds;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

/** MI-100 (application starts, health endpoint) and MI-102 (/api/v1, problem details, correlation ID). */
@SpringBootTest
@Import(ApiFoundationTest.ThrowingController.class)
class ApiFoundationTest {

    private static final String HEX32 = "^[0-9a-f]{32}$";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CorrelationIdFilter correlationIdFilter;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(correlationIdFilter).build();
    }

    @Test
    void healthEndpointIsUp() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void livenessAndReadinessProbesAreExposed() throws Exception {
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }

    @Test
    void systemInfoIsServedUnderApiV1() throws Exception {
        mvc.perform(get("/api/v1/system/info").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.service").value("microide-backend"))
                .andExpect(jsonPath("$.apiVersion").value("v1"))
                .andExpect(jsonPath("$.version").isNotEmpty());
    }

    @Test
    void generatesCorrelationIdWhenMissing() throws Exception {
        mvc.perform(get("/api/v1/system/info"))
                .andExpect(header().string(CorrelationIds.HEADER, matchesPattern(HEX32)));
    }

    @Test
    void echoesValidClientCorrelationIdNormalised() throws Exception {
        String clientId = "0123456789ABCDEF0123456789ABCDEF";
        mvc.perform(get("/api/v1/system/info").header(CorrelationIds.HEADER, clientId))
                .andExpect(header().string(CorrelationIds.HEADER, clientId.toLowerCase()));
    }

    @Test
    void replacesMalformedCorrelationId() throws Exception {
        mvc.perform(get("/api/v1/system/info").header(CorrelationIds.HEADER, "not-valid"))
                .andExpect(header().string(CorrelationIds.HEADER, matchesPattern(HEX32)));
    }

    @Test
    void unknownEndpointReturnsProblemDetailsWithCorrelationId() throws Exception {
        mvc.perform(get("/api/v1/does-not-exist").header(CorrelationIds.HEADER, "ffffffffffffffffffffffffffffffff"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Content-Type", "application/problem+json"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.correlationId").value("ffffffffffffffffffffffffffffffff"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void unexpectedErrorDoesNotLeakInternalMessage() throws Exception {
        mvc.perform(get("/api/v1/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.type").value("urn:microide:problem:unexpected"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(jsonPath("$.correlationId", matchesPattern(HEX32)));
    }

    @Test
    void unifiedOpenApiV1ContractCoversAllModules() throws Exception {
        try (var stream = getClass().getResourceAsStream("/openapi/microide-v1.yaml")) {
            org.junit.jupiter.api.Assertions.assertNotNull(stream, "openapi/microide-v1.yaml must exist");
            String yaml = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            for (String path : java.util.List.of(
                    "openapi: 3.1.0", "/system/info:", "/auth/token:", "/boards:", "/libraries/resolve:",
                    "/projects/{id}/versions/{version}/restore:", "/builds/{id}/logs/stream:",
                    "/builds/{id}/artifact/download:")) {
                org.junit.jupiter.api.Assertions.assertTrue(yaml.contains(path), "missing OpenAPI entry: " + path);
            }
        }
    }

    @RestController
    static class ThrowingController {
        @GetMapping("/api/v1/test/boom")
        String boom() {
            throw new IllegalStateException("secret internal detail");
        }
    }
}
