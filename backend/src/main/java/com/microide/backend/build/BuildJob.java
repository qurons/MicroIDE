package com.microide.backend.build;

import java.time.Instant;
import java.util.List;

/**
 * A build job (MI-114 / MI-132 / MI-153). Immutable value; transitions produce a new instance.
 * {@code artifactObjectId} is set once the build succeeds and its firmware is stored via
 * {@link com.microide.backend.storage.ObjectStorage}; {@code lockedDependencies} records pinned libraries
 * and {@code correlationId} links the API request through the queue to the build worker.
 */
public record BuildJob(
        String id,
        String ownerId,
        String boardFqbn,
        String sourceRef,
        BuildStatus status,
        String idempotencyKey,
        Instant createdAt,
        Instant startedAt,
        Instant finishedAt,
        String artifactObjectId,
        String error,
        List<CreateBuildRequest.LockedDependency> lockedDependencies,
        String correlationId
) {
    public BuildJob {
        lockedDependencies = lockedDependencies == null ? List.of() : List.copyOf(lockedDependencies);
    }

    public BuildJob(
            String id,
            String ownerId,
            String boardFqbn,
            String sourceRef,
            BuildStatus status,
            String idempotencyKey,
            Instant createdAt,
            Instant startedAt,
            Instant finishedAt,
            String artifactObjectId,
            String error) {
        this(id, ownerId, boardFqbn, sourceRef, status, idempotencyKey, createdAt, startedAt, finishedAt,
                artifactObjectId, error, List.of(), null);
    }

    public BuildJob withStatus(BuildStatus next, Instant at) {
        return new BuildJob(id, ownerId, boardFqbn, sourceRef, next, idempotencyKey, createdAt,
                next == BuildStatus.RUNNING ? at : startedAt,
                next.isTerminal() ? at : finishedAt,
                artifactObjectId, error, lockedDependencies, correlationId);
    }

    public BuildJob withArtifact(String artifactObjectId, Instant at) {
        return new BuildJob(id, ownerId, boardFqbn, sourceRef, BuildStatus.SUCCEEDED, idempotencyKey,
                createdAt, startedAt, at, artifactObjectId, null, lockedDependencies, correlationId);
    }
}
