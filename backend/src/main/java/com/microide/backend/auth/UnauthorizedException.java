package com.microide.backend.auth;

/** 401 — missing/invalid/expired/revoked credential (MI-103). */
public class UnauthorizedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UnauthorizedException(String message) {
        super(message);
    }
}
