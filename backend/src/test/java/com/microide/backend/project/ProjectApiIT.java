package com.microide.backend.project;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.microide.backend.audit.AuditLogger;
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
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

/** MI-140: project CRUD + ownership + source checksum against a real PostgreSQL container (Testcontainers). */
@SpringBootTest(
        properties = {"microide.projects.enabled=true", "spring.autoconfigure.exclude="})
@Testcontainers
class ProjectApiIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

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
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(AuthFilter.class)).build();
    }

    private String bearer(String user) {
        return "Bearer " + tokens.issue(user, Set.of(Role.USER)).accessToken();
    }


    @Test
    void crudOwnershipAndChecksum() throws Exception {
        // create
        MvcResult created = mvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer("alice"))
                        .content("{\"name\":\"Blink\",\"boardFqbn\":\"arduino:avr:uno\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerId").value("alice"))
                .andExpect(jsonPath("$.version").value(1))
                .andReturn();
        String id = json.readTree(created.getResponse().getContentAsString()).get("id").asString();

        // unauthorized without a token
        mvc.perform(get("/api/v1/projects")).andExpect(status().isUnauthorized());

        // list + get
        mvc.perform(get("/api/v1/projects").header("Authorization", bearer("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Blink"));
        mvc.perform(get("/api/v1/projects/" + id).header("Authorization", bearer("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));

        // another user cannot see it (no existence leak → 404)
        mvc.perform(get("/api/v1/projects/" + id).header("Authorization", bearer("bob")))
                .andExpect(status().isNotFound());

        // upload source with a correct checksum
        byte[] archive = "PK-fake-zip-bytes".getBytes(StandardCharsets.UTF_8);
        String sha = Checksums.sha256Hex(archive);
        mvc.perform(post("/api/v1/projects/" + id + "/source")
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .header("Authorization", bearer("alice"))
                        .header("X-Checksum-Sha256", sha)
                        .content(archive))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceSha256").value(sha))
                .andExpect(jsonPath("$.version").value(2));

        // download round-trips the bytes
        mvc.perform(get("/api/v1/projects/" + id + "/source").header("Authorization", bearer("alice")))
                .andExpect(status().isOk())
                .andExpect(content().bytes(archive));

        // wrong checksum rejected
        mvc.perform(post("/api/v1/projects/" + id + "/source")
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .header("Authorization", bearer("alice"))
                        .header("X-Checksum-Sha256", "deadbeef")
                        .content(archive))
                .andExpect(status().isBadRequest());

        // update + delete
        mvc.perform(put("/api/v1/projects/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer("alice"))
                        .content("{\"name\":\"Blink2\",\"boardFqbn\":\"esp32:esp32:esp32s3\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Blink2"))
                .andExpect(jsonPath("$.version").value(3));
        mvc.perform(delete("/api/v1/projects/" + id).header("Authorization", bearer("alice")))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/projects/" + id).header("Authorization", bearer("alice")))
                .andExpect(status().isNotFound());
    }

    @Test
    void versionHistoryListsSnapshotsAndRestoresOlderVersionAsCopyWithAudit() throws Exception {
        auditLogger.clearRecent();
        MvcResult created = mvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer("alice"))
                        .content("{\"name\":\"Sensor\",\"boardFqbn\":\"esp32:esp32:esp32s3\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String id = json.readTree(created.getResponse().getContentAsString()).get("id").asString();

        byte[] v2Bytes = "version-one-code".getBytes(StandardCharsets.UTF_8);
        byte[] v3Bytes = "version-two-code".getBytes(StandardCharsets.UTF_8);
        mvc.perform(post("/api/v1/projects/" + id + "/source")
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .header("Authorization", bearer("alice"))
                        .header("X-Checksum-Sha256", Checksums.sha256Hex(v2Bytes))
                        .content(v2Bytes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));
        mvc.perform(post("/api/v1/projects/" + id + "/source")
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .header("Authorization", bearer("alice"))
                        .header("X-Checksum-Sha256", Checksums.sha256Hex(v3Bytes))
                        .content(v3Bytes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3));

        // Version list returns both snapshots newest first
        mvc.perform(get("/api/v1/projects/" + id + "/versions").header("Authorization", bearer("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].version").value(3))
                .andExpect(jsonPath("$[1].version").value(2));

        // Restore v2 as a brand-new project copy
        MvcResult restored = mvc.perform(post("/api/v1/projects/" + id + "/versions/2/restore")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bearer("alice"))
                        .content("{\"name\":\"Sensor Restored\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Sensor Restored"))
                .andExpect(jsonPath("$.boardFqbn").value("esp32:esp32:esp32s3"))
                .andReturn();
        String copyId = json.readTree(restored.getResponse().getContentAsString()).get("id").asString();
        assertNotEquals(id, copyId);

        // Copy has v2 bytes; original still has v3 bytes
        mvc.perform(get("/api/v1/projects/" + copyId + "/source").header("Authorization", bearer("alice")))
                .andExpect(status().isOk())
                .andExpect(content().bytes(v2Bytes));
        mvc.perform(get("/api/v1/projects/" + id + "/source").header("Authorization", bearer("alice")))
                .andExpect(status().isOk())
                .andExpect(content().bytes(v3Bytes));

        // Audit event recorded for restore-as-copy
        assertTrue(auditLogger.recentEvents().stream().anyMatch(e ->
                "project.version.restore_copy".equals(e.action())
                        && "alice".equals(e.actorId())
                        && copyId.equals(e.resourceId())));
    }
}
