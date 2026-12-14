package com.microide.backend.build;

import java.time.Instant;

/** One build log line (MI-114). Ordered by {@code seq}; streamed to the client (SSE in MI-115). */
public record BuildLog(long seq, Instant at, String level, String message) {
}
