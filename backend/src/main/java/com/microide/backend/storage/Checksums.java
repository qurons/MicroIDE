package com.microide.backend.storage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** SHA-256 helpers for object integrity (MI-104). */
public final class Checksums {

    private Checksums() {
    }

    /** Lowercase hex SHA-256 of {@code data}. */
    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /** Constant-time-ish comparison of a hex digest (case-insensitive). */
    public static boolean matches(String expectedHex, byte[] data) {
        if (expectedHex == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expectedHex.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII),
                sha256Hex(data).getBytes(StandardCharsets.US_ASCII));
    }
}
