package com.microide.backend.storage;

import java.time.Instant;

/** Metadata for a stored object (MI-104). Content bytes are not part of this value type. */
public record StoredObject(String ownerId, String key, int sizeBytes, String sha256, Instant createdAt, Instant expiresAt) {
}
