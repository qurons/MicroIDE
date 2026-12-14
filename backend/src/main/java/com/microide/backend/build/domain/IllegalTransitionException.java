package com.microide.backend.build.domain;

import com.microide.backend.build.BuildStatus;

/** Thrown when a {@link BuildEvent} is not allowed from the current {@link BuildStatus} (MI-110). */
public class IllegalTransitionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final BuildStatus from;
    private final BuildEvent event;

    public IllegalTransitionException(BuildStatus from, BuildEvent event) {
        super("build event " + event + " is not allowed from state " + from);
        this.from = from;
        this.event = event;
    }

    public BuildStatus from() {
        return from;
    }

    public BuildEvent event() {
        return event;
    }
}
