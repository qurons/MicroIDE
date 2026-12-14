package com.microide.backend.build.domain;

import com.microide.backend.build.BuildStatus;
import java.time.Instant;

/**
 * Build domain aggregate (MI-110). Immutable; {@link #apply} advances the lifecycle through the canonical
 * {@link BuildStateMachine} and enforces retry/cancel semantics (attempt budget on {@link BuildEvent#RETRY}).
 * This is the transition authority the API (MI-114) and worker (MI-113) converge on; idempotency of creation
 * is handled at the repository/service boundary (a duplicate request returns the existing build).
 */
public record Build(
        String id,
        BuildStatus status,
        int attempts,
        int maxAttempts,
        String error,
        Instant createdAt,
        Instant updatedAt
) {

    public static Build create(String id, int maxAttempts, Instant now) {
        return new Build(id, BuildStatus.QUEUED, 0, maxAttempts, null, now, now);
    }

    /** Applies {@code event}; throws {@link IllegalTransitionException} if not allowed, {@link RetryExhaustedException} if retries are spent. */
    public Build apply(BuildEvent event, Instant now) {
        BuildStatus to = BuildStateMachine.next(status, event);
        return switch (event) {
            case FAIL -> new Build(id, to, attempts + 1, maxAttempts, "build failed", createdAt, now);
            case RETRY -> {
                if (attempts >= maxAttempts) {
                    throw new RetryExhaustedException(id, attempts, maxAttempts);
                }
                yield new Build(id, to, attempts, maxAttempts, null, createdAt, now);
            }
            case SUCCEED -> new Build(id, to, attempts, maxAttempts, null, createdAt, now);
            case START -> new Build(id, to, attempts, maxAttempts, error, createdAt, now);
            case CANCEL -> new Build(id, to, attempts, maxAttempts, error, createdAt, now);
        };
    }

    public boolean isTerminal() {
        return BuildStateMachine.isTerminal(status);
    }
}
