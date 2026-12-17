package com.microide.backend.storage;

import java.time.Duration;
import java.time.Instant;

/**
 * S3-compatible object storage abstraction (MI-104). The build pipeline and artifact endpoints depend only
 * on this interface, so the concrete backend (AWS S3, MinIO, R2, …) is swappable without touching callers.
 *
 * <p>Ownership model: every object lives under an {@code ownerId} namespace. A caller may only read/delete
 * objects they own; a foreign owner's key surfaces as {@link StorageException.Kind#ACCESS_DENIED} rather than
 * leaking existence (acceptance: "unauthorized user artifact ololmaydi"). {@link #presignGet} mints a
 * short-lived token that grants read access to a bearer without revealing the owner's credentials.
 *
 * <p>{@link InMemoryObjectStorage} is the reference implementation used in tests; the production
 * {@code S3ObjectStorageAdapter} (AWS SDK v2 {@code S3Client}) plugs in here once a MinIO image / S3 egress
 * is available in CI (docs/notes/MI-104-object-storage.md).
 */
public interface ObjectStorage {

    /**
     * Stores {@code data} under {@code ownerId/key}. If {@code expectedSha256} is non-null it must match the
     * computed digest or the write is rejected. {@code retention} sets the expiry; {@link #purgeExpired}
     * enforces it.
     */
    StoredObject put(String ownerId, String key, byte[] data, String expectedSha256, Duration retention);

    /** Reads an owned object's bytes, verifying its stored checksum. */
    byte[] get(String requestingOwnerId, String key);

    StoredObject stat(String ownerId, String key);

    boolean exists(String ownerId, String key);

    void delete(String ownerId, String key);

    /** Mints a time-limited read token for an owned object. */
    PresignedUrl presignGet(String ownerId, String key, Duration ttl, Instant now);

    /** Redeems a presigned token (bearer access); fails if the token is unknown or expired. */
    byte[] getWithToken(String token, Instant now);

    /** Removes objects whose retention has elapsed; returns the number purged. */
    int purgeExpired(Instant now);

    /** Deletes all stored objects belonging to {@code ownerId} (e.g. on account deletion). */
    int deleteAllByOwner(String ownerId);
}
