package com.microide.backend.build;

import java.util.List;

/**
 * Body for creating a build (MI-114 / MI-132). Idempotency is supplied via the {@code Idempotency-Key}
 * header; {@code lockedDependencies} optionally pins the resolved MI-131 library lockfile entries.
 */
public record CreateBuildRequest(
        String boardFqbn,
        String sourceRef,
        List<LockedDependency> lockedDependencies
) {
    public CreateBuildRequest(String boardFqbn, String sourceRef) {
        this(boardFqbn, sourceRef, List.of());
    }

    public CreateBuildRequest {
        lockedDependencies = lockedDependencies == null ? List.of() : List.copyOf(lockedDependencies);
    }

    public record LockedDependency(String libraryId, String version, String sha256) {
    }
}
