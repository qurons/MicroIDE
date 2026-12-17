package com.microide.backend.queue;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Durable PostgreSQL implementation of {@link JobQueue} (MI-113) over the Flyway-managed {@code job_queue}
 * table (V5). Uses {@code SELECT ... FOR UPDATE SKIP LOCKED LIMIT 1} inside a transaction so concurrent
 * workers never double-claim a job even across multiple backend instances.
 */
public class JdbcJobQueue implements JobQueue {

    private static final RowMapper<Job> MAPPER = (ResultSet rs, int n) -> new Job(
            rs.getString("id"),
            rs.getString("type"),
            rs.getString("payload"),
            JobState.valueOf(rs.getString("state")),
            rs.getInt("attempts"),
            rs.getInt("max_attempts"),
            rs.getString("worker_id"),
            toInstant(rs.getTimestamp("lease_expires_at")),
            rs.getString("last_error"),
            toInstant(rs.getTimestamp("created_at")),
            toInstant(rs.getTimestamp("updated_at")));

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public JdbcJobQueue(JdbcTemplate jdbc, PlatformTransactionManager txManager) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(txManager);
    }

    @Override
    public Job enqueue(String id, String type, String payload, int maxAttempts, Instant now) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1");
        }
        Timestamp ts = Timestamp.from(now);
        jdbc.update(
                "INSERT INTO job_queue (id, type, payload, state, attempts, max_attempts, worker_id, lease_expires_at, last_error, created_at, updated_at) "
                        + "VALUES (?,?,?,?,0,?,NULL,NULL,NULL,?,?)",
                id, type, payload, JobState.QUEUED.name(), maxAttempts, ts, ts);
        return new Job(id, type, payload, JobState.QUEUED, 0, maxAttempts, null, null, null, now, now);
    }

    @Override
    public Optional<Job> claim(String workerId, Instant now, Duration lease) {
        return tx.execute(status -> {
            List<Job> picked = jdbc.query(
                    "SELECT * FROM job_queue WHERE state = 'QUEUED' ORDER BY created_at ASC, id ASC FOR UPDATE SKIP LOCKED LIMIT 1",
                    MAPPER);
            if (picked.isEmpty()) {
                return Optional.empty();
            }
            Job job = picked.getFirst();
            Instant expiresAt = now.plus(lease);
            int nextAttempts = job.attempts() + 1;
            jdbc.update(
                    "UPDATE job_queue SET state = ?, worker_id = ?, attempts = ?, lease_expires_at = ?, updated_at = ? WHERE id = ?",
                    JobState.LEASED.name(), workerId, nextAttempts, Timestamp.from(expiresAt), Timestamp.from(now), job.id());
            return Optional.of(new Job(
                    job.id(), job.type(), job.payload(), JobState.LEASED, nextAttempts, job.maxAttempts(),
                    workerId, expiresAt, job.error(), job.createdAt(), now));
        });
    }

    @Override
    public boolean heartbeat(String jobId, String workerId, Instant now, Duration lease) {
        int updated = jdbc.update(
                "UPDATE job_queue SET lease_expires_at = ?, updated_at = ? WHERE id = ? AND state = 'LEASED' AND worker_id = ?",
                Timestamp.from(now.plus(lease)), Timestamp.from(now), jobId, workerId);
        return updated == 1;
    }

    @Override
    public boolean complete(String jobId, String workerId, Instant now) {
        int updated = jdbc.update(
                "UPDATE job_queue SET state = 'SUCCEEDED', lease_expires_at = NULL, updated_at = ? "
                        + "WHERE id = ? AND state = 'LEASED' AND worker_id = ?",
                Timestamp.from(now), jobId, workerId);
        return updated == 1;
    }

    @Override
    public boolean fail(String jobId, String workerId, String error, Instant now) {
        int updated = jdbc.update(
                "UPDATE job_queue SET state = CASE WHEN attempts < max_attempts THEN 'QUEUED' ELSE 'DEAD' END, "
                        + "worker_id = NULL, lease_expires_at = NULL, last_error = ?, updated_at = ? "
                        + "WHERE id = ? AND state = 'LEASED' AND worker_id = ?",
                error, Timestamp.from(now), jobId, workerId);
        return updated == 1;
    }

    @Override
    public boolean failTerminal(String jobId, String workerId, String error, Instant now) {
        int updated = jdbc.update(
                "UPDATE job_queue SET state = 'DEAD', worker_id = NULL, lease_expires_at = NULL, last_error = ?, updated_at = ? "
                        + "WHERE id = ? AND state = 'LEASED' AND worker_id = ?",
                error, Timestamp.from(now), jobId, workerId);
        return updated == 1;
    }

    @Override
    public boolean cancel(String jobId, Instant now) {
        int updated = jdbc.update(
                "UPDATE job_queue SET state = 'CANCELLED', worker_id = NULL, lease_expires_at = NULL, updated_at = ? "
                        + "WHERE id = ? AND state IN ('QUEUED', 'LEASED')",
                Timestamp.from(now), jobId);
        return updated == 1;
    }

    @Override
    public int reapExpiredLeases(Instant now) {
        return jdbc.update(
                "UPDATE job_queue SET state = CASE WHEN attempts < max_attempts THEN 'QUEUED' ELSE 'DEAD' END, "
                        + "worker_id = NULL, lease_expires_at = NULL, last_error = 'lease expired', updated_at = ? "
                        + "WHERE state = 'LEASED' AND lease_expires_at IS NOT NULL AND lease_expires_at <= ?",
                Timestamp.from(now), Timestamp.from(now));
    }

    @Override
    public Optional<Job> find(String jobId) {
        return jdbc.query("SELECT * FROM job_queue WHERE id = ?", MAPPER, jobId).stream().findFirst();
    }

    @Override
    public List<WorkerHealth> workerHealth(Instant now) {
        return jdbc.query(
                "SELECT worker_id, COUNT(*) AS cnt FROM job_queue "
                        + "WHERE state = 'LEASED' AND worker_id IS NOT NULL AND lease_expires_at > ? "
                        + "GROUP BY worker_id ORDER BY worker_id",
                (rs, n) -> new WorkerHealth(rs.getString("worker_id"), rs.getInt("cnt")),
                Timestamp.from(now));
    }

    @Override
    public int queuedCount() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM job_queue WHERE state = 'QUEUED'", Integer.class);
        return count == null ? 0 : count;
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
