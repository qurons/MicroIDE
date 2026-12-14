package com.microide.backend.storage;

/**
 * Typed storage failure (MI-104). The kind maps cleanly onto a Problem Details status in the API layer and
 * is what the UI / build pipeline branches on — never a raw SDK exception.
 */
public class StorageException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Kind {
        NOT_FOUND,
        ACCESS_DENIED,
        CHECKSUM_MISMATCH,
        INVALID_KEY,
        EXPIRED,
    }

    private final Kind kind;

    public StorageException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
