package com.microide.backend.queue;

import java.time.Instant;

/**
 * A queue job (MI-113). Immutable; every state transition returns a new instance so the queue can apply
 * changes atomically under a per-key lock. {@code workerId} / {@code leaseExpiresAt} are set while LEASED.
 */
public record Job(
        String id,
        String type,
        String payload,
        JobState state,
        int attempts,
        int maxAttempts,
        String workerId,
        Instant leaseExpiresAt,
        String error,
        Instant createdAt,
        Instant updatedAt
) {

    public static Job enqueue(String id, String type, String payload, int maxAttempts, Instant now) {
        return new Job(id, type, payload, JobState.QUEUED, 0, maxAttempts, null, null, null, now, now);
    }

    Job leased(String worker, Instant expiresAt) {
        return new Job(id, type, payload, JobState.LEASED, attempts, maxAttempts, worker, expiresAt, error,
                createdAt, expiresAt);
    }

    Job withAttempts(int newAttempts) {
        return new Job(id, type, payload, state, newAttempts, maxAttempts, workerId, leaseExpiresAt, error,
                createdAt, updatedAt);
    }

    Job succeeded(Instant now) {
        return new Job(id, type, payload, JobState.SUCCEEDED, attempts, maxAttempts, null, null, null,
                createdAt, now);
    }

    Job dead(String reason, Instant now) {
        return new Job(id, type, payload, JobState.DEAD, attempts, maxAttempts, null, null, reason, createdAt, now);
    }

    Job requeued(String reason, Instant now) {
        return new Job(id, type, payload, JobState.QUEUED, attempts, maxAttempts, null, null, reason, createdAt, now);
    }

    Job cancelled(Instant now) {
        return new Job(id, type, payload, JobState.CANCELLED, attempts, maxAttempts, null, null, "cancelled",
                createdAt, now);
    }
}
