package com.microide.backend.build;

/**
 * Build lifecycle states (MI-114). Terminal states: {@link #SUCCEEDED}, {@link #FAILED}, {@link #CANCELLED}.
 * Legal transitions are enforced in {@link BuildService}; the full state-machine rules + persistence land in
 * MI-110 (domain) and MI-113 (queue/worker).
 */
public enum BuildStatus {
    QUEUED,
    RUNNING,
    SUCCEEDED,
    FAILED,
    CANCELLED,
    ;

    public boolean isTerminal() {
        return this == SUCCEEDED || this == FAILED || this == CANCELLED;
    }
}
