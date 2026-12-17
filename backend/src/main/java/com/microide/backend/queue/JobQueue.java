package com.microide.backend.queue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Job queue / orchestrator port (MI-113) backing the build pipeline. Guarantees: a job is claimed by at most
 * one worker at a time (atomic claim), leases expire so a crashed worker's job is recovered, failures retry
 * up to {@code maxAttempts} then move to a dead-letter state, and jobs can be cancelled.
 *
 * <p>{@link InMemoryJobQueue} is the reference implementation used in tests; the production adapter is a
 * Postgres-backed queue using {@code SELECT … FOR UPDATE SKIP LOCKED} + a {@code lease_expires_at} column
 * (same contract, durable), wired to MI-110 build jobs and the MI-114 API.
 */
public interface JobQueue {

    Job enqueue(String id, String type, String payload, int maxAttempts, Instant now);

    /** Atomically claims the next QUEUED job for {@code workerId}, or empty if none available. */
    Optional<Job> claim(String workerId, Instant now, Duration lease);

    /** Renews the lease; returns false if the job is gone, not LEASED, or leased by another worker. */
    boolean heartbeat(String jobId, String workerId, Instant now, Duration lease);

    boolean complete(String jobId, String workerId, Instant now);

    /** Records a retryable failure: requeues for retry while attempts remain, otherwise moves to DEAD. */
    boolean fail(String jobId, String workerId, String error, Instant now);

    /** Records a terminal (non-retryable) failure such as a deterministic compiler error; moves straight to DEAD. */
    default boolean failTerminal(String jobId, String workerId, String error, Instant now) {
        return fail(jobId, workerId, error, now);
    }

    boolean cancel(String jobId, Instant now);

    /** Recovers jobs whose lease expired (crashed workers): requeue or dead-letter. Returns count reaped. */
    int reapExpiredLeases(Instant now);

    Optional<Job> find(String jobId);

    List<WorkerHealth> workerHealth(Instant now);

    /** Current number of jobs in QUEUED state (MI-153 queue-depth observability). */
    int queuedCount();
}
