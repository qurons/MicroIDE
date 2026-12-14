package com.microide.backend.build;

/** Typed build-API failure mapped to a Problem Details status by {@code BuildApiAdvice} (MI-114). */
public class BuildException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Kind {
        NOT_FOUND,
        INVALID_TRANSITION,
        VALIDATION,
    }

    private final Kind kind;

    public BuildException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
