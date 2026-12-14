package com.microide.backend.project;

import java.time.Instant;
import java.util.UUID;

/** Project metadata (MI-140). {@code sourceSha256}/{@code sourceObjectKey} track the uploaded source archive. */
public record Project(
        UUID id,
        String ownerId,
        String name,
        String boardFqbn,
        String sourceSha256,
        String sourceObjectKey,
        Instant createdAt,
        Instant updatedAt
) {
}
