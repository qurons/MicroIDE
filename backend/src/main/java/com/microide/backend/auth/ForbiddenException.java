package com.microide.backend.auth;

/** 403 — authenticated but not permitted (e.g. accessing another user's resource) (MI-103). */
public class ForbiddenException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ForbiddenException(String message) {
        super(message);
    }
}
