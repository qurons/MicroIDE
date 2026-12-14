package com.microide.backend.storage;

import java.time.Instant;

/** A time-limited, token-granted read URL for a private object (MI-104). */
public record PresignedUrl(String url, String token, Instant expiresAt) {
}
