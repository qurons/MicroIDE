package com.microide.backend.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.microide.backend.auth.AuthFilter;
import com.microide.backend.queue.JdbcJobQueue;
import com.microide.backend.queue.JobQueue;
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
 * Verifies Spring Boot auto-wires PostgreSQL {@link JdbcBuildRepository} and {@link JdbcJobQueue} when a
 * live datasource is present, and that HTTP {@code POST /api/v1/builds} persists both the build record/logs
 * and the durable worker queue entry in PostgreSQL 17.
 */
@SpringBootTest(properties = {"spring.autoconfigure.exclude="})
@Testcontainers
class BuildPersistenceAutoWiringIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private BuildRepository buildRepository;
    @Autowired
    private JobQueue jobQueue;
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
    void autoWiresJdbcBuildRepositoryAndJobQueueAndPersistsHttpBuild() throws Exception {
        assertInstanceOf(JdbcBuildRepository.class, buildRepository);
        assertInstanceOf(JdbcJobQueue.class, jobQueue);

        // 1. Register real user account in PostgreSQL (V7__users.sql) and receive JWT
        MvcResult tokenRes = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@microide.uz\",\"password\":\"StrongPass#2026\",\"displayName\":\"Alice\",\"username\":\"alice_dev\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String accessToken = json.readTree(tokenRes.getResponse().getContentAsString()).get("accessToken").asString();

        // 2. Submit build with idempotency key
        MvcResult createRes = mvc.perform(post("/api/v1/builds")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "pg-e2e-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"boardFqbn\":\"esp32:esp32:esp32s3\",\"sourceRef\":\"projects/p1/source.zip\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andReturn();
        JsonNode created = json.readTree(createRes.getResponse().getContentAsString());
        String buildId = created.get("id").asString();

        // 3. Verify durable persistence in PostgreSQL build_job + build_log + job_queue
        assertTrue(buildRepository.find(buildId).isPresent());
        assertEquals(1, buildRepository.logs(buildId).size());
        assertTrue(jobQueue.find(buildId).isPresent());
        assertEquals("build", jobQueue.find(buildId).get().type());

        // 4. Verify idempotent retry does not duplicate the queue job
        mvc.perform(post("/api/v1/builds")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "pg-e2e-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"boardFqbn\":\"esp32:esp32:esp32s3\",\"sourceRef\":\"projects/p1/source.zip\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(buildId));

        // 5. Read back via HTTP GET
        mvc.perform(get("/api/v1/builds/" + buildId)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.boardFqbn").value("esp32:esp32:esp32s3"));
    }
}
