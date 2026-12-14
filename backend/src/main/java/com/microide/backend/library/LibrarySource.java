package com.microide.backend.library;

/** Origin registry/repository for a library (MI-130). */
public record LibrarySource(String name, String url, TrustLevel trustLevel) {

    public enum TrustLevel {
        TRUSTED,
        UNTRUSTED
    }

    public boolean untrusted() {
        return trustLevel != TrustLevel.TRUSTED;
    }
}
