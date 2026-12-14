package com.microide.backend.build.api;

import java.time.Instant;

/** Artifact metadata response (MI-114): size + integrity digest, not the bytes (download via presigned URL). */
public record ArtifactDto(String buildId, String objectKey, int sizeBytes, String sha256, Instant expiresAt) {
}
