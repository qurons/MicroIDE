package com.microide.backend.build.domain;

/** Events that drive the build lifecycle (MI-110). Validity is decided by {@link BuildStateMachine}. */
public enum BuildEvent {
    START,
    SUCCEED,
    FAIL,
    CANCEL,
    RETRY,
}
