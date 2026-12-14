package com.microide.backend.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microide.backend.storage.InMemoryObjectStorage;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** MI-110 / MI-114 / MI-115: durable Postgres build job + monotonic log persistence on real PostgreSQL 17. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "spring.autoconfigure.exclude=")
@Testcontainers
class JdbcBuildRepositoryIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private JdbcTemplate jdbc;

    private BuildService service;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM build_log");
        jdbc.update("DELETE FROM build_job");
        service = new BuildService(new JdbcBuildRepository(jdbc), new InMemoryObjectStorage());
    }

    @Test
    void persistsBuildLifecycleIdempotencyAndMonotonicLogsSince() {
        BuildJob first = service.create("alice", "idem-pg-1", new CreateBuildRequest("esp32:esp32:esp32s3", "src/main.ino"));
        BuildJob duplicate = service.create("alice", "idem-pg-1", new CreateBuildRequest("esp32:esp32:esp32s3", "src/main.ino"));
        assertEquals(first.id(), duplicate.id());

        service.start(first.id());
        service.appendLog(first.id(), "INFO", "compiling sketch");
        service.succeed(first.id(), "bin-bytes".getBytes(StandardCharsets.UTF_8));

        BuildJob reloaded = service.get("alice", first.id());
        assertEquals(BuildStatus.SUCCEEDED, reloaded.status());
        assertTrue(reloaded.artifactObjectId().endsWith("/firmware.bin"));

        List<BuildLog> all = service.logs("alice", first.id());
        assertEquals(4, all.size()); // queued, started, compiling, succeeded
        assertEquals(List.of(0L, 1L, 2L, 3L), all.stream().map(BuildLog::seq).toList());

        List<BuildLog> resumed = new JdbcBuildRepository(jdbc).logsSince(first.id(), 1L);
        assertEquals(List.of(2L, 3L), resumed.stream().map(BuildLog::seq).toList());
    }
}
