package com.microide.backend.project;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/**
 * JdbcTemplate-backed project persistence (MI-140) over the Flyway-managed {@code project} table (V1–V3).
 * A plain class (not a stereotype bean) so it is only wired when the datasource is present — see
 * {@link ProjectConfiguration}.
 */
public class ProjectRepository {

    private final JdbcTemplate jdbc;

    public ProjectRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<Project> MAPPER = (ResultSet rs, int n) -> new Project(
            UUID.fromString(rs.getString("id")),
            rs.getString("owner_id"),
            rs.getString("name"),
            rs.getString("board_fqbn"),
            rs.getString("source_sha256"),
            rs.getString("source_object_key"),
            rs.getLong("version"),
            toInstant(rs.getTimestamp("created_at")),
            toInstant(rs.getTimestamp("updated_at")));

    public Project create(UUID id, String ownerId, String name, String boardFqbn) {
        Instant now = Instant.now();
        jdbc.update(
                "INSERT INTO project (id, owner_id, name, board_fqbn, version, created_at, updated_at) VALUES (?,?,?,?,1,?,?)",
                id, ownerId, name, boardFqbn, Timestamp.from(now), Timestamp.from(now));
        return new Project(id, ownerId, name, boardFqbn, null, null, 1L, now, now);
    }

    public Optional<Project> find(UUID id) {
        return jdbc.query("SELECT * FROM project WHERE id = ?", MAPPER, id).stream().findFirst();
    }

    public List<Project> listByOwner(String ownerId) {
        return jdbc.query("SELECT * FROM project WHERE owner_id = ? ORDER BY created_at DESC", MAPPER, ownerId);
    }

    public void update(UUID id, String name, String boardFqbn) {
        jdbc.update("UPDATE project SET name = ?, board_fqbn = ?, version = version + 1, updated_at = ? WHERE id = ?",
                name, boardFqbn, Timestamp.from(Instant.now()), id);
    }

    public void updateSource(UUID id, String sha256, String objectKey) {
        jdbc.update(
                "UPDATE project SET source_sha256 = ?, source_object_key = ?, version = version + 1, updated_at = ? WHERE id = ?",
                sha256, objectKey, Timestamp.from(Instant.now()), id);
    }

    public void delete(UUID id) {
        jdbc.update("DELETE FROM project WHERE id = ?", id);
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
