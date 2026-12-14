package com.microide.backend.storage;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class InMemoryObjectStorageTest {

    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();
    private final byte[] data = "firmware-bytes".getBytes();

    @Test
    void putThenGetRoundTrips() {
        StoredObject meta = storage.put("alice", "build/1/app.bin", data, null, Duration.ofDays(7));
        assertEquals(data.length, meta.sizeBytes());
        assertEquals(Checksums.sha256Hex(data), meta.sha256());
        assertTrue(java.util.Arrays.equals(data, storage.get("alice", "build/1/app.bin")));
        assertTrue(storage.exists("alice", "build/1/app.bin"));
    }

    @Test
    void putRejectsChecksumMismatch() {
        StorageException e = assertThrows(StorageException.class,
                () -> storage.put("alice", "a.bin", data, "deadbeef", Duration.ofDays(1)));
        assertEquals(StorageException.Kind.CHECKSUM_MISMATCH, e.kind());
    }

    @Test
    void putAcceptsCorrectChecksum() {
        String sha = Checksums.sha256Hex(data);
        assertDoesNotThrow(() -> storage.put("alice", "a.bin", data, sha, Duration.ofDays(1)));
    }

    @Test
    void otherOwnerCannotReadOrDelete() {
        storage.put("alice", "app.bin", data, null, Duration.ofDays(7));
        StorageException e = assertThrows(StorageException.class, () -> storage.get("bob", "app.bin"));
        assertEquals(StorageException.Kind.NOT_FOUND, e.kind());
        assertFalse(storage.exists("bob", "app.bin"));
        assertThrows(StorageException.class, () -> storage.delete("bob", "app.bin"));
        assertTrue(storage.exists("alice", "app.bin")); // alice's copy untouched
    }

    @Test
    void rejectsPathTraversal() {
        assertThrows(StorageException.class, () -> storage.put("alice", "../secret", data, null, Duration.ofDays(1)));
        assertThrows(StorageException.class, () -> storage.put("alice", "a/../../b", data, null, Duration.ofDays(1)));
        assertThrows(StorageException.class, () -> storage.put("alice", "/abs", data, null, Duration.ofDays(1)));
    }

    @Test
    void presignedTokenGrantsBearerReadUntilExpiry() {
        storage.put("alice", "app.bin", data, null, Duration.ofDays(7));
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        PresignedUrl url = storage.presignGet("alice", "app.bin", Duration.ofMinutes(5), now);

        assertTrue(java.util.Arrays.equals(data, storage.getWithToken(url.token(), now.plusSeconds(10))));
        assertThrows(StorageException.class, () -> storage.getWithToken(url.token(), now.plusSeconds(600)));
        assertThrows(StorageException.class, () -> storage.getWithToken("bogus-token", now));
    }

    @Test
    void retentionPurgesExpiredObjects() {
        storage.put("alice", "temp.bin", data, null, Duration.ofHours(1));
        Instant future = Instant.now().plus(Duration.ofHours(2));
        assertEquals(1, storage.purgeExpired(future));
        assertFalse(storage.exists("alice", "temp.bin"));
    }
}
