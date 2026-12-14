package com.microide.backend.project;

import java.time.Instant;
import java.util.UUID;

/** Immutable project source snapshot metadata (MI-142). */
public record ProjectSnapshotRecord(
        UUID id,
        UUID projectId,
        long version,
        String sourceSha256,
        String sourceObjectKey,
        long sizeBytes,
        Instant createdAt
) {
}
