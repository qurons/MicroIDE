package com.microide.backend.storage;

/**
 * Validates and normalises object-storage keys (MI-104). Rejects path traversal and unsafe characters before
 * anything reaches a bucket, mirroring the ZIP path-traversal guard used elsewhere (MI-023/MI-150).
 */
final class ObjectKey {

    private static final int MAX_LENGTH = 512;

    private ObjectKey() {
    }

    /** Validates a single path segment (owner id or object key). Throws {@link StorageException} if unsafe. */
    static String requireSafe(String value, String field) {
        if (value == null || value.isEmpty()) {
            throw new StorageException(StorageException.Kind.INVALID_KEY, field + " must not be empty");
        }
        if (value.length() > MAX_LENGTH) {
            throw new StorageException(StorageException.Kind.INVALID_KEY, field + " too long");
        }
        if (value.contains("..") || value.startsWith("/") || value.endsWith("/")) {
            throw new StorageException(StorageException.Kind.INVALID_KEY, field + " contains unsafe path");
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '/';
            if (!ok) {
                throw new StorageException(StorageException.Kind.INVALID_KEY, field + " has illegal char '" + c + "'");
            }
        }
        return value;
    }
}
