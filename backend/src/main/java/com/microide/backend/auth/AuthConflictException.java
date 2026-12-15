package com.microide.backend.auth;

/** Thrown when registration or profile update collides with an existing email or username (HTTP 409). */
public class AuthConflictException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public AuthConflictException(String message) {
        super(message);
    }
}
