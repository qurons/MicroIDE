package com.microide.backend.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.microide.backend.auth.AuthFilter;
import com.microide.backend.auth.Role;
import com.microide.backend.auth.TokenService;
import com.microide.backend.storage.Checksums;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/** MI-114 / MI-115 / MI-103: build REST API — JWT auth, create/get/cancel/logs/SSE/artifact download, idempotency and ownership checks. */
@SpringBootTest
class BuildApiTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private BuildService service;

    @Autowired
    private TokenService tokens;

    @Autowired
    private ObjectMapper json;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(AuthFilter.class)).build();
    }

    private String bearer(String user) {
        return "Bearer " + tokens.issue(user, Set.of(Role.USER)).accessToken();
    }

    private String create(String user, String idempotencyKey) throws Exception {
        String body = json.writeValueAsString(new CreateBuildRequest("esp32:esp32:esp32s3", "proj-1/main.ino"));
        return mvc.perform(post("/api/v1/builds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer(user))
                        .header("Idempotency-Key", idempotencyKey)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private String idOf(String response) throws Exception {
        return json.readTree(response).get("id").asString();
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        String body = json.writeValueAsString(new CreateBuildRequest("esp32:esp32:esp32s3", "proj-1/main.ino"));
        mvc.perform(post("/api/v1/builds").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/builds/some-id"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getReturnsStatus() throws Exception {
        String id = idOf(create("alice", "k-get"));
        mvc.perform(get("/api/v1/builds/" + id).header("Authorization", bearer("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("QUEUED"));
    }

    @Test
    void cancelTransitionsToCancelled() throws Exception {
        String id = idOf(create("alice", "k-cancel"));
        mvc.perform(post("/api/v1/builds/" + id + "/cancel").header("Authorization", bearer("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void idempotentCreateReturnsSameBuild() throws Exception {
        String first = idOf(create("alice", "k-idem"));
        String second = idOf(create("alice", "k-idem"));
        assertEquals(first, second);
    }

    @Test
    void otherUserCannotAccessBuild() throws Exception {
        String id = idOf(create("alice", "k-owner"));
        mvc.perform(get("/api/v1/builds/" + id).header("Authorization", bearer("bob")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:microide:problem:build.not_found"));
    }

    @Test
    void logsStreamQueuedEvent() throws Exception {
        String id = idOf(create("alice", "k-logs"));
        mvc.perform(get("/api/v1/builds/" + id + "/logs").header("Authorization", bearer("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].message").value("build queued"));
    }

    @Test
    void artifactMetadataAndBinaryDownloadAvailableAfterSuccess() throws Exception {
        String id = idOf(create("alice", "k-artifact"));
        byte[] firmware = "firmware".getBytes(StandardCharsets.UTF_8);
        service.start(id);
        service.succeed(id, firmware);

        mvc.perform(get("/api/v1/builds/" + id + "/artifact").header("Authorization", bearer("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.buildId").value(id))
                .andExpect(jsonPath("$.sizeBytes").value(8))
                .andExpect(jsonPath("$.sha256").value(Checksums.sha256Hex(firmware)));

        mvc.perform(get("/api/v1/builds/" + id + "/artifact/download").header("Authorization", bearer("alice")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(header().string("X-Checksum-Sha256", Checksums.sha256Hex(firmware)))
                .andExpect(content().bytes(firmware));

        // Cross-owner cannot download firmware (no existence leak -> 404)
        mvc.perform(get("/api/v1/builds/" + id + "/artifact/download").header("Authorization", bearer("bob")))
                .andExpect(status().isNotFound());
    }

    @Test
    void artifactMissingBeforeSuccess() throws Exception {
        String id = idOf(create("alice", "k-noart"));
        mvc.perform(get("/api/v1/builds/" + id + "/artifact").header("Authorization", bearer("alice")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/builds/" + id + "/artifact/download").header("Authorization", bearer("alice")))
                .andExpect(status().isNotFound());
    }

    @Test
    void cancelAfterSuccessIsConflict() throws Exception {
        String id = idOf(create("alice", "k-terminal"));
        service.start(id);
        service.succeed(id, "x".getBytes(StandardCharsets.UTF_8));
        mvc.perform(post("/api/v1/builds/" + id + "/cancel").header("Authorization", bearer("alice")))
                .andExpect(status().isConflict());
    }

    @Test
    void createRejectsBlankBoard() throws Exception {
        mvc.perform(post("/api/v1/builds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer("alice"))
                        .content(json.writeValueAsString(new CreateBuildRequest("", "proj-1/main.ino"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sseStreamResumesAfterLastEventId() throws Exception {
        String id = idOf(create("alice", "k-sse")); // seq 0 = "build queued"
        service.appendLog(id, "INFO", "compiling"); // seq 1
        service.appendLog(id, "INFO", "linking");   // seq 2

        MvcResult result = mvc.perform(get("/api/v1/builds/" + id + "/logs/stream")
                        .header("Authorization", bearer("alice"))
                        .header("Last-Event-ID", "0")
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andReturn();
        if (result.getRequest().isAsyncStarted()) {
            result = mvc.perform(asyncDispatch(result)).andReturn();
        }
        String body = result.getResponse().getContentAsString();
        assertTrue(body.contains("compiling") && body.contains("linking"), body);
        assertFalse(body.contains("build queued"), "events <= Last-Event-ID must not be replayed: " + body);
    }

    @Test
    void createPreservesLockedDependenciesFromRequest() throws Exception {
        CreateBuildRequest req = new CreateBuildRequest(
                "esp32:esp32:esp32s3",
                "proj-1/main.ino",
                java.util.List.of(new CreateBuildRequest.LockedDependency("arduinojson", "7.2.0", "sha-720")));
        mvc.perform(post("/api/v1/builds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer("alice"))
                        .header("Idempotency-Key", "k-lock")
                        .content(json.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lockedDependencies.length()").value(1))
                .andExpect(jsonPath("$.lockedDependencies[0].libraryId").value("arduinojson"))
                .andExpect(jsonPath("$.lockedDependencies[0].version").value("7.2.0"));
    }
}
