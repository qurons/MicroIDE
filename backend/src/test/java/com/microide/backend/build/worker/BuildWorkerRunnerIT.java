package com.microide.backend.build.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.microide.backend.auth.AuthFilter;
import com.microide.backend.storage.Checksums;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Full-stack integration test verifying HTTP Auth -> Build Create -> PostgreSQL JobQueue ->
 * {@link BuildWorkerRunner} background compilation -> SUCCEEDED status -> SSE logs -> binary artifact
 * download with verified SHA-256 checksum.
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=",
        "microide.worker.enabled=true",
        "microide.worker.compiler=local-sim",
        "microide.worker.poll-interval-ms=100"
})
@Testcontainers
class BuildWorkerRunnerIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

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
    void fullStackHttpToWorkerToArtifactDownloadRoundTrip() throws Exception {
        // 1. Register real user account in PostgreSQL (V7__users.sql) & authenticate
        MvcResult authRes = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"builder@microide.uz\",\"password\":\"BuildPass#2026\",\"displayName\":\"Builder\",\"username\":\"builder_dev\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String token = json.readTree(authRes.getResponse().getContentAsString()).get("accessToken").asString();

        // 2. Upload real workspace ZIP source snapshot (P0-01)
        ByteArrayOutputStream zipOut = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipOut)) {
            zos.putNextEntry(new ZipEntry("src/main.ino"));
            zos.write("void setup(){}\nvoid loop(){}\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        MvcResult uploadRes = mvc.perform(post("/api/v1/builds/sources")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/zip")
                        .content(zipOut.toByteArray()))
                .andExpect(status().isCreated())
                .andReturn();
        String sourceRef = json.readTree(uploadRes.getResponse().getContentAsString()).get("sourceRef").asString();

        // 3. Submit Cloud Build with uploaded sourceRef
        MvcResult createRes = mvc.perform(post("/api/v1/builds")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "worker-it-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"boardFqbn\":\"esp32:esp32:esp32s3\",\"sourceRef\":\"" + sourceRef + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String buildId = json.readTree(createRes.getResponse().getContentAsString()).get("id").asString();

        // 3. Poll until BuildWorkerRunner completes the job from PostgreSQL job_queue
        String statusStr = "QUEUED";
        for (int attempt = 0; attempt < 50; attempt++) {
            MvcResult getRes = mvc.perform(get("/api/v1/builds/" + buildId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode node = json.readTree(getRes.getResponse().getContentAsString());
            statusStr = node.get("status").asString();
            if ("SUCCEEDED".equals(statusStr) || "FAILED".equals(statusStr)) {
                break;
            }
            Thread.sleep(100);
        }
        assertEquals("SUCCEEDED", statusStr);

        // 4. Verify persisted compiler logs
        MvcResult logsRes = mvc.perform(get("/api/v1/builds/" + buildId + "/logs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode logs = json.readTree(logsRes.getResponse().getContentAsString());
        assertTrue(logs.size() >= 4, "Expected queued + compiler + succeeded logs, got: " + logs.size());

        // 5. Download compiled firmware artifact and verify SHA-256 header matches payload
        MvcResult downloadRes = mvc.perform(get("/api/v1/builds/" + buildId + "/artifact/download")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Checksum-Sha256"))
                .andReturn();
        byte[] bytes = downloadRes.getResponse().getContentAsByteArray();
        String headerSha = downloadRes.getResponse().getHeader("X-Checksum-Sha256");
        assertNotNull(headerSha);
        assertTrue(bytes.length > 0);
        assertEquals(Checksums.sha256Hex(bytes), headerSha);
    }
}
