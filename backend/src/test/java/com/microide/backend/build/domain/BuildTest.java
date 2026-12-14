package com.microide.backend.build.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microide.backend.build.BuildStatus;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class BuildTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void happyPathQueuedToSucceeded() {
        Build build = Build.create("b1", 3, T0);
        assertEquals(BuildStatus.QUEUED, build.status());
        build = build.apply(BuildEvent.START, T0);
        assertEquals(BuildStatus.RUNNING, build.status());
        build = build.apply(BuildEvent.SUCCEED, T0);
        assertEquals(BuildStatus.SUCCEEDED, build.status());
        assertTrue(build.isTerminal());
    }

    @Test
    void illegalTransitionsRejected() {
        Build queued = Build.create("b1", 3, T0);
        assertThrows(IllegalTransitionException.class, () -> queued.apply(BuildEvent.SUCCEED, T0));
        assertThrows(IllegalTransitionException.class, () -> queued.apply(BuildEvent.RETRY, T0));

        Build running = queued.apply(BuildEvent.START, T0);
        assertThrows(IllegalTransitionException.class, () -> running.apply(BuildEvent.START, T0));

        Build succeeded = running.apply(BuildEvent.SUCCEED, T0);
        assertThrows(IllegalTransitionException.class, () -> succeeded.apply(BuildEvent.CANCEL, T0));
        assertThrows(IllegalTransitionException.class, () -> succeeded.apply(BuildEvent.RETRY, T0));
    }

    @Test
    void cancelAllowedFromQueuedAndRunning() {
        Build queued = Build.create("b1", 3, T0);
        assertEquals(BuildStatus.CANCELLED, queued.apply(BuildEvent.CANCEL, T0).status());
        Build running = queued.apply(BuildEvent.START, T0);
        assertEquals(BuildStatus.CANCELLED, running.apply(BuildEvent.CANCEL, T0).status());
    }

    @Test
    void failCountsAttemptsAndRetryRespectsBudget() {
        Build build = Build.create("b1", 2, T0)
                .apply(BuildEvent.START, T0)
                .apply(BuildEvent.FAIL, T0);
        assertEquals(BuildStatus.FAILED, build.status());
        assertEquals(1, build.attempts());

        build = build.apply(BuildEvent.RETRY, T0); // 1 < 2 → allowed
        assertEquals(BuildStatus.QUEUED, build.status());

        build = build.apply(BuildEvent.START, T0).apply(BuildEvent.FAIL, T0); // attempts → 2
        assertEquals(2, build.attempts());
        Build exhausted = build;
        assertThrows(RetryExhaustedException.class, () -> exhausted.apply(BuildEvent.RETRY, T0));
    }

    @Test
    void stateMachinePredicateHelpers() {
        assertTrue(BuildStateMachine.can(BuildStatus.QUEUED, BuildEvent.START));
        assertFalse(BuildStateMachine.can(BuildStatus.SUCCEEDED, BuildEvent.START));
        assertTrue(BuildStateMachine.isTerminal(BuildStatus.CANCELLED));
        assertFalse(BuildStateMachine.isTerminal(BuildStatus.RUNNING));
    }
}
