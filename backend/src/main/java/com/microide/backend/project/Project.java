package com.microide.backend.project;

import java.time.Instant;
import java.util.UUID;

/**
 * Project metadata (MI-140). {@code sourceSha256}/{@code sourceObjectKey} track the uploaded source archive;
 * {@code version} is a monotonic server counter (starts at 1, increments on metadata or source mutation)
 * backing MI-141 optimistic conflict detection.
 */
public record Project(
        UUID id,
        String ownerId,
        String name,
        String boardFqbn,
        String sourceSha256,
        String sourceObjectKey,
        long version,
        Instant createdAt,
        Instant updatedAt
) {
}
