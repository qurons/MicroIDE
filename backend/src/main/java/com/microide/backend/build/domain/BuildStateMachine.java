package com.microide.backend.build.domain;

import com.microide.backend.build.BuildStatus;
import java.util.Map;
import java.util.Set;

/**
 * Canonical build state machine (MI-110). A single source of truth for which {@link BuildEvent} is legal from
 * each {@link BuildStatus} and the resulting state. Illegal transitions throw {@link IllegalTransitionException}
 * (acceptance: "noto'g'ri status transition rad etiladi"). Terminal states (SUCCEEDED, CANCELLED) accept no
 * events; FAILED is retryable via {@link BuildEvent#RETRY} subject to the attempt budget enforced by {@link Build}.
 */
public final class BuildStateMachine {

    private static final Map<BuildStatus, Map<BuildEvent, BuildStatus>> TRANSITIONS = Map.of(
            BuildStatus.QUEUED, Map.of(
                    BuildEvent.START, BuildStatus.RUNNING,
                    BuildEvent.FAIL, BuildStatus.FAILED,
                    BuildEvent.CANCEL, BuildStatus.CANCELLED),
            BuildStatus.RUNNING, Map.of(
                    BuildEvent.SUCCEED, BuildStatus.SUCCEEDED,
                    BuildEvent.FAIL, BuildStatus.FAILED,
                    BuildEvent.CANCEL, BuildStatus.CANCELLED),
            BuildStatus.FAILED, Map.of(
                    BuildEvent.RETRY, BuildStatus.QUEUED),
            BuildStatus.SUCCEEDED, Map.of(),
            BuildStatus.CANCELLED, Map.of()
    );

    private static final Set<BuildStatus> TERMINAL = Set.of(BuildStatus.SUCCEEDED, BuildStatus.CANCELLED);

    private BuildStateMachine() {
    }

    public static BuildStatus next(BuildStatus from, BuildEvent event) {
        BuildStatus to = TRANSITIONS.getOrDefault(from, Map.of()).get(event);
        if (to == null) {
            throw new IllegalTransitionException(from, event);
        }
        return to;
    }

    public static boolean can(BuildStatus from, BuildEvent event) {
        return TRANSITIONS.getOrDefault(from, Map.of()).containsKey(event);
    }

    public static boolean isTerminal(BuildStatus status) {
        return TERMINAL.contains(status);
    }
}
