package com.microide.backend.build;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.databind.ObjectMapper;

/**
 * Durable PostgreSQL implementation of {@link BuildRepository} (MI-110 / MI-114 / MI-115 / P1-07) over the
 * Flyway-managed {@code build_job} and {@code build_log} tables (V6/V8). Assigns per-build monotonic log
 * sequence IDs for gapless SSE {@code Last-Event-ID} resume and persists {@code locked_dependencies_json}.
 */
public class JdbcBuildRepository implements BuildRepository {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final RowMapper<BuildJob> JOB_MAPPER = (ResultSet rs, int n) -> new BuildJob(
            rs.getString("id"),
            rs.getString("owner_id"),
            rs.getString("board_fqbn"),
            rs.getString("source_ref"),
            BuildStatus.valueOf(rs.getString("status")),
            rs.getString("idempotency_key"),
            toInstant(rs.getTimestamp("created_at")),
            toInstant(rs.getTimestamp("started_at")),
            toInstant(rs.getTimestamp("finished_at")),
            rs.getString("artifact_object_id"),
            rs.getString("error"),
            deserializeDeps(rs.getString("locked_dependencies_json")),
            rs.getString("correlation_id"));

    private static final RowMapper<BuildLog> LOG_MAPPER = (ResultSet rs, int n) -> new BuildLog(
            rs.getLong("seq"),
            toInstant(rs.getTimestamp("at")),
            rs.getString("level"),
            rs.getString("message"));

    private final JdbcTemplate jdbc;

    public JdbcBuildRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(BuildJob job) {
        jdbc.update(
                "INSERT INTO build_job (id, owner_id, board_fqbn, source_ref, status, idempotency_key, "
                        + "created_at, started_at, finished_at, artifact_object_id, error, correlation_id, locked_dependencies_json) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?) "
                        + "ON CONFLICT (id) DO UPDATE SET status = EXCLUDED.status, started_at = EXCLUDED.started_at, "
                        + "finished_at = EXCLUDED.finished_at, artifact_object_id = EXCLUDED.artifact_object_id, "
                        + "error = EXCLUDED.error, correlation_id = EXCLUDED.correlation_id, "
                        + "locked_dependencies_json = EXCLUDED.locked_dependencies_json",
                job.id(), job.ownerId(), job.boardFqbn(), job.sourceRef(), job.status().name(),
                job.idempotencyKey(), toTs(job.createdAt()), toTs(job.startedAt()), toTs(job.finishedAt()),
                job.artifactObjectId(), job.error(), job.correlationId(), serializeDeps(job.lockedDependencies()));
    }

    @Override
    public Optional<BuildJob> find(String id) {
        return jdbc.query("SELECT * FROM build_job WHERE id = ?", JOB_MAPPER, id).stream().findFirst();
    }

    @Override
    public Optional<BuildJob> findByIdempotencyKey(String ownerId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return Optional.empty();
        }
        return jdbc.query(
                "SELECT * FROM build_job WHERE owner_id = ? AND idempotency_key = ?",
                JOB_MAPPER, ownerId, idempotencyKey).stream().findFirst();
    }

    @Override
    public void appendLog(String buildId, String level, String message) {
        jdbc.update(
                "INSERT INTO build_log (build_id, seq, at, level, message) "
                        + "VALUES (?, COALESCE((SELECT MAX(seq) + 1 FROM build_log WHERE build_id = ?), 0), ?, ?, ?)",
                buildId, buildId, Timestamp.from(Instant.now()), level, message);
    }

    @Override
    public List<BuildLog> logs(String buildId) {
        return jdbc.query(
                "SELECT seq, at, level, message FROM build_log WHERE build_id = ? ORDER BY seq ASC",
                LOG_MAPPER, buildId);
    }

    @Override
    public List<BuildLog> logsSince(String buildId, long afterSeq) {
        return jdbc.query(
                "SELECT seq, at, level, message FROM build_log WHERE build_id = ? AND seq > ? ORDER BY seq ASC",
                LOG_MAPPER, buildId, afterSeq);
    }

    @Override
    public List<BuildJob> listByOwner(String ownerId, int limit) {
        return jdbc.query(
                "SELECT * FROM build_job WHERE owner_id = ? ORDER BY created_at DESC LIMIT ?",
                JOB_MAPPER, ownerId, Math.max(1, limit));
    }

    @Override
    public List<BuildJob> listRecent(int limit) {
        return jdbc.query(
                "SELECT * FROM build_job ORDER BY created_at DESC LIMIT ?",
                JOB_MAPPER, Math.max(1, limit));
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    private static Timestamp toTs(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static String serializeDeps(List<CreateBuildRequest.LockedDependency> deps) {
        if (deps == null || deps.isEmpty()) {
            return "[]";
        }
        return JSON.writeValueAsString(deps);
    }

    private static List<CreateBuildRequest.LockedDependency> deserializeDeps(String raw) {
        if (raw == null || raw.isBlank() || "[]".equals(raw.trim())) {
            return List.of();
        }
        try {
            CreateBuildRequest.LockedDependency[] arr =
                    JSON.readValue(raw, CreateBuildRequest.LockedDependency[].class);
            return arr == null ? List.of() : Arrays.asList(arr);
        } catch (RuntimeException e) {
            return List.of();
        }
    }
}
