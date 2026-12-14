package com.microide.backend;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * MI-101: Flyway applies the baseline and the schema is usable against a real PostgreSQL container
 * (Testcontainers). The {@code test} profile excludes DataSource/Flyway autoconfig so the web tests run
 * without a DB; this test clears that exclusion and wires the datasource to the container via
 * {@link ServiceConnection}.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "spring.autoconfigure.exclude=")
@Testcontainers
class DatabaseMigrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void flywayRecordsBaselineVersionOnFreshDatabase() {
        Integer applied = jdbc.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '1' AND success = true",
                Integer.class);
        assertThat(applied).isEqualTo(1);
    }

    @Test
    void projectTableCreatedByBaselineIsUsable() {
        String owner = "owner-" + UUID.randomUUID();
        jdbc.update("INSERT INTO project (id, owner_id, name, board_fqbn) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), owner, "Blink", "arduino:avr:uno");

        List<Map<String, Object>> rows =
                jdbc.queryForList("SELECT name, board_fqbn, version FROM project WHERE owner_id = ?", owner);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("name")).isEqualTo("Blink");
        assertThat(rows.get(0).get("board_fqbn")).isEqualTo("arduino:avr:uno");
        assertThat(rows.get(0).get("version")).isEqualTo(1L);
    }
}
