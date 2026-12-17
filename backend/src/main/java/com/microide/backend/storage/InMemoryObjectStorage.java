package com.microide.backend.storage;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static com.microide.backend.storage.StorageException.Kind.CHECKSUM_MISMATCH;
import static com.microide.backend.storage.StorageException.Kind.EXPIRED;
import static com.microide.backend.storage.StorageException.Kind.INVALID_KEY;
import static com.microide.backend.storage.StorageException.Kind.NOT_FOUND;

/**
 * Reference {@link ObjectStorage} implementation (MI-104) backed by an in-memory map with the same
 * ownership / checksum / presign / retention semantics an S3 backend must provide. Used for tests and as the
 * behavioural contract the production {@code S3ObjectStorageAdapter} must satisfy. Not for production
 * (no durability).
 */
public class InMemoryObjectStorage implements ObjectStorage {

    private record Entry(byte[] data, String sha256, String ownerId, String key, Instant createdAt, Instant expiresAt) {
    }

    private record Grant(String ownerId, String key, Instant expiresAt) {
    }

    private final Map<String, Entry> objects = new ConcurrentHashMap<>();
    private final Map<String, Grant> grants = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    private static String path(String ownerId, String key) {
        return ownerId + "/" + key;
    }

    @Override
    public StoredObject put(String ownerId, String key, byte[] data, String expectedSha256, Duration retention) {
        String owner = ObjectKey.requireSafe(ownerId, "ownerId");
        String name = ObjectKey.requireSafe(key, "key");
        if (data == null) {
            throw new StorageException(INVALID_KEY, "data must not be null");
        }
        if (expectedSha256 != null && !Checksums.matches(expectedSha256, data)) {
            throw new StorageException(CHECKSUM_MISMATCH, "sha256 does not match content");
        }
        Instant now = Instant.now();
        Instant expiresAt = retention == null ? Instant.MAX : now.plus(retention);
        String sha = Checksums.sha256Hex(data);
        objects.put(path(owner, name), new Entry(data.clone(), sha, owner, name, now, expiresAt));
        return new StoredObject(owner, name, data.length, sha, now, expiresAt);
    }

    @Override
    public byte[] get(String requestingOwnerId, String key) {
        Entry entry = requireOwned(requestingOwnerId, key);
        if (!Checksums.matches(entry.sha256(), entry.data())) {
            throw new StorageException(CHECKSUM_MISMATCH, "stored object failed integrity check");
        }
        return entry.data().clone();
    }

    @Override
    public StoredObject stat(String ownerId, String key) {
        Entry entry = requireOwned(ownerId, key);
        return new StoredObject(entry.ownerId(), entry.key(), entry.data().length, entry.sha256(),
                entry.createdAt(), entry.expiresAt());
    }

    @Override
    public boolean exists(String ownerId, String key) {
        try {
            requireOwned(ownerId, key);
            return true;
        } catch (StorageException e) {
            return false;
        }
    }

    @Override
    public void delete(String ownerId, String key) {
        Entry entry = requireOwned(ownerId, key);
        objects.remove(path(entry.ownerId(), entry.key()));
    }

    @Override
    public PresignedUrl presignGet(String ownerId, String key, Duration ttl, Instant now) {
        Entry entry = requireOwned(ownerId, key);
        byte[] nonce = new byte[24];
        random.nextBytes(nonce);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(nonce);
        Instant expiresAt = now.plus(ttl);
        grants.put(token, new Grant(entry.ownerId(), entry.key(), expiresAt));
        String url = "https://storage.invalid/objects/" + entry.ownerId() + "/" + entry.key()
                + "?token=" + token + "&expires=" + expiresAt.getEpochSecond();
        return new PresignedUrl(url, token, expiresAt);
    }

    @Override
    public byte[] getWithToken(String token, Instant now) {
        Grant grant = grants.get(token);
        if (grant == null) {
            throw new StorageException(NOT_FOUND, "unknown presign token");
        }
        if (!now.isBefore(grant.expiresAt())) {
            grants.remove(token);
            throw new StorageException(EXPIRED, "presign token expired");
        }
        Entry entry = objects.get(path(grant.ownerId(), grant.key()));
        if (entry == null) {
            throw new StorageException(NOT_FOUND, "object no longer present");
        }
        return entry.data().clone();
    }

    @Override
    public int purgeExpired(Instant now) {
        int purged = 0;
        for (Map.Entry<String, Entry> it : objects.entrySet()) {
            if (!now.isBefore(it.getValue().expiresAt())) {
                objects.remove(it.getKey());
                purged++;
            }
        }
        grants.values().removeIf(grant -> !now.isBefore(grant.expiresAt()));
        return purged;
    }

    @Override
    public int deleteAllByOwner(String ownerId) {
        String owner = ObjectKey.requireSafe(ownerId, "ownerId");
        String prefix = owner + "/";
        int deleted = 0;
        for (String key : objects.keySet()) {
            if (key.startsWith(prefix)) {
                if (objects.remove(key) != null) {
                    deleted++;
                }
            }
        }
        grants.values().removeIf(grant -> owner.equals(grant.ownerId()));
        return deleted;
    }

    /**
     * Resolves an object within {@code ownerId}'s namespace. A key that exists only under another owner is
     * reported as {@link StorageException.Kind#NOT_FOUND} so callers never learn whether the object exists
     * elsewhere (no existence leak).
     */
    private Entry requireOwned(String ownerId, String key) {
        String owner = ObjectKey.requireSafe(ownerId, "ownerId");
        String name = ObjectKey.requireSafe(key, "key");
        Entry entry = objects.get(path(owner, name));
        if (entry == null) {
            throw new StorageException(NOT_FOUND, "object not found");
        }
        return entry;
    }
}
