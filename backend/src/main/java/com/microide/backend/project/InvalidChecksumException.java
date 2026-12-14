package com.microide.backend.project;

/** 400 — uploaded source checksum does not match the bytes (MI-140). */
class InvalidChecksumException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    InvalidChecksumException() {
        super("source checksum does not match content");
    }
}
