package com.microide.backend.build;

import java.time.Instant;

/**
 * A build job (MI-114). Immutable value; transitions produce a new instance. {@code artifactObjectId} is set
 * once the build succeeds and its firmware is stored via {@link com.microide.backend.storage.ObjectStorage}.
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
        String error
) {

    public BuildJob withStatus(BuildStatus next, Instant at) {
        return new BuildJob(id, ownerId, boardFqbn, sourceRef, next, idempotencyKey, createdAt,
                next == BuildStatus.RUNNING ? at : startedAt,
                next.isTerminal() ? at : finishedAt,
                artifactObjectId, error);
    }

    public BuildJob withArtifact(String artifactObjectId, Instant at) {
        return new BuildJob(id, ownerId, boardFqbn, sourceRef, BuildStatus.SUCCEEDED, idempotencyKey,
                createdAt, startedAt, at, artifactObjectId, null);
    }
}
