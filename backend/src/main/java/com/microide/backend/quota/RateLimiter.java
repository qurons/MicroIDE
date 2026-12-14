package com.microide.backend.quota;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe fixed-window per-key rate limiter (MI-151). Time is passed explicitly so unit tests are
 * deterministic without sleeping; a bounded map size prevents unbounded memory growth under key churn.
 */
public class RateLimiter {

    private static final int MAX_KEYS = 10_000;

    public record Decision(boolean allowed, int remaining, long retryAfterSeconds) {
    }

    private record Window(Instant windowStart, int count) {
    }

    private final int maxRequests;
    private final Duration windowDuration;
    private final ConcurrentHashMap<String, Window> buckets = new ConcurrentHashMap<>();

    public RateLimiter(int maxRequests, Duration windowDuration) {
        if (maxRequests <= 0) {
            throw new IllegalArgumentException("maxRequests must be > 0");
        }
        if (windowDuration == null || windowDuration.isZero() || windowDuration.isNegative()) {
            throw new IllegalArgumentException("windowDuration must be positive");
        }
        this.maxRequests = maxRequests;
        this.windowDuration = windowDuration;
    }

    public Decision tryAcquire(String key, Instant now) {
        String safeKey = (key == null || key.isBlank()) ? "anonymous" : key;
        if (buckets.size() > MAX_KEYS) {
            buckets.entrySet().removeIf(e -> !now.isBefore(e.getValue().windowStart().plus(windowDuration)));
        }
        final Decision[] decision = new Decision[1];
        buckets.compute(safeKey, (k, existing) -> {
            if (existing == null || !now.isBefore(existing.windowStart().plus(windowDuration))) {
                decision[0] = new Decision(true, maxRequests - 1, 0L);
                return new Window(now, 1);
            }
            if (existing.count() < maxRequests) {
                int next = existing.count() + 1;
                decision[0] = new Decision(true, maxRequests - next, 0L);
                return new Window(existing.windowStart(), next);
            }
            long retryAfter = Math.max(1L, Duration.between(now, existing.windowStart().plus(windowDuration)).toSeconds());
            decision[0] = new Decision(false, 0, retryAfter);
            return existing;
        });
        return decision[0];
    }
}
