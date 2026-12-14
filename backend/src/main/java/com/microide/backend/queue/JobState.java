package com.microide.backend.queue;

/**
 * Job lifecycle states (MI-113). A leased job whose worker stops heartbeating is reaped back to
 * {@link #QUEUED} for retry, or to {@link #DEAD} (dead-letter) once retries are exhausted.
 */
public enum JobState {
    QUEUED,
    LEASED,
    SUCCEEDED,
    DEAD,
    CANCELLED,
    ;

    public boolean isTerminal() {
        return this == SUCCEEDED || this == DEAD || this == CANCELLED;
    }
}
