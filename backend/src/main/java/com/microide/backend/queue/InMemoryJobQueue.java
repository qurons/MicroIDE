package com.microide.backend.queue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe in-memory {@link JobQueue} (MI-113). Atomic claim and every state transition use per-key
 * {@link ConcurrentHashMap#compute} so two workers can never lease the same job; expired leases are reaped
 * for retry/dead-letter to model crash recovery. Time is injected via {@link Instant} params, making the
 * behaviour fully deterministic in tests. The production adapter is Postgres {@code FOR UPDATE SKIP LOCKED}.
 */
public class InMemoryJobQueue implements JobQueue {

    private final Map<String, Job> jobs = new ConcurrentHashMap<>();

    @Override
    public Job enqueue(String id, String type, String payload, int maxAttempts, Instant now) {
        Job job = Job.enqueue(id, type, payload, maxAttempts, now);
        jobs.put(id, job);
        return job;
    }

    @Override
    public Optional<Job> claim(String workerId, Instant now, Duration lease) {
        for (String id : new ArrayList<>(jobs.keySet())) {
            AtomicBoolean won = new AtomicBoolean();
            AtomicReference<Job> outcome = new AtomicReference<>();
            jobs.compute(id, (key, current) -> {
                if (current != null && current.state() == JobState.QUEUED) {
                    Job leased = current.leased(workerId, now.plus(lease));
                    won.set(true);
                    outcome.set(leased);
                    return leased;
                }
                return current;
            });
            if (won.get()) {
                return Optional.of(outcome.get());
            }
        }
        return Optional.empty();
    }

    @Override
    public boolean heartbeat(String jobId, String workerId, Instant now, Duration lease) {
        return transition(jobId, job -> job.state() == JobState.LEASED && workerId.equals(job.workerId()),
                job -> job.leased(workerId, now.plus(lease)));
    }

    @Override
    public boolean complete(String jobId, String workerId, Instant now) {
        return transition(jobId, job -> job.state() == JobState.LEASED && workerId.equals(job.workerId()),
                job -> job.succeeded(now));
    }

    @Override
    public boolean fail(String jobId, String workerId, String error, Instant now) {
        return transition(jobId, job -> job.state() == JobState.LEASED && workerId.equals(job.workerId()),
                job -> {
                    Job bumped = job.withAttempts(job.attempts() + 1);
                    return bumped.attempts() >= bumped.maxAttempts() ? bumped.dead(error, now) : bumped.requeued(error, now);
                });
    }

    @Override
    public boolean failTerminal(String jobId, String workerId, String error, Instant now) {
        return transition(jobId, job -> job.state() == JobState.LEASED && workerId.equals(job.workerId()),
                job -> job.withAttempts(job.attempts() + 1).dead(error, now));
    }

    @Override
    public boolean cancel(String jobId, Instant now) {
        return transition(jobId, job -> job.state() == JobState.QUEUED || job.state() == JobState.LEASED,
                job -> job.cancelled(now));
    }

    @Override
    public int reapExpiredLeases(Instant now) {
        AtomicInteger reaped = new AtomicInteger();
        for (String id : new ArrayList<>(jobs.keySet())) {
            jobs.computeIfPresent(id, (key, job) -> {
                boolean expired = job.state() == JobState.LEASED
                        && job.leaseExpiresAt() != null && now.isAfter(job.leaseExpiresAt());
                if (!expired) {
                    return job;
                }
                reaped.incrementAndGet();
                Job bumped = job.withAttempts(job.attempts() + 1);
                return bumped.attempts() >= bumped.maxAttempts()
                        ? bumped.dead("lease expired", now)
                        : bumped.requeued("lease expired", now);
            });
        }
        return reaped.get();
    }

    @Override
    public Optional<Job> find(String jobId) {
        return Optional.ofNullable(jobs.get(jobId));
    }

    @Override
    public List<WorkerHealth> workerHealth(Instant now) {
        Map<String, Integer> counts = new HashMap<>();
        for (Job job : jobs.values()) {
            if (job.state() == JobState.LEASED && job.leaseExpiresAt() != null && now.isBefore(job.leaseExpiresAt())) {
                counts.merge(job.workerId(), 1, Integer::sum);
            }
        }
        List<WorkerHealth> health = new ArrayList<>();
        counts.forEach((worker, count) -> health.add(new WorkerHealth(worker, count)));
        return health;
    }

    @Override
    public int queuedCount() {
        int queued = 0;
        for (Job job : jobs.values()) {
            if (job.state() == JobState.QUEUED) {
                queued++;
            }
        }
        return queued;
    }

    /** Applies {@code update} to a job only while {@code guard} holds, atomically; returns whether it applied. */
    private boolean transition(String jobId, java.util.function.Predicate<Job> guard,
            java.util.function.Function<Job, Job> update) {
        AtomicBoolean applied = newAtomicFalse();
        jobs.computeIfPresent(jobId, (key, job) -> {
            if (guard.test(job)) {
                applied.set(true);
                return update.apply(job);
            }
            return job;
        });
        return applied.get();
    }

    private static AtomicBoolean newAtomicFalse() {
        return new AtomicBoolean(false);
    }
}
