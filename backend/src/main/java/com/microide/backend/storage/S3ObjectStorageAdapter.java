package com.microide.backend.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import static com.microide.backend.storage.StorageException.Kind.CHECKSUM_MISMATCH;
import static com.microide.backend.storage.StorageException.Kind.EXPIRED;
import static com.microide.backend.storage.StorageException.Kind.INVALID_KEY;
import static com.microide.backend.storage.StorageException.Kind.NOT_FOUND;

/**
 * Production {@link ObjectStorage} over an S3-compatible backend (AWS S3 / MinIO / R2) using AWS SDK v2
 * (MI-104-full). It preserves the exact semantics the {@link InMemoryObjectStorage} reference defines:
 * owner-namespaced private keys, client-side SHA-256 integrity + expected-checksum, real S3 presigned GET
 * URLs as read tokens, and retention enforced by {@link #purgeExpired}.
 *
 * <p>Ownership is enforced by the key layout {@code ownerId/key}: a caller can only address objects under
 * their own prefix, so a foreign owner's key resolves to {@link StorageException.Kind#NOT_FOUND} (no
 * existence leak), matching the reference. Retention/expiry is stored as S3 user metadata
 * ({@code mi-expires-at}, epoch seconds) and swept by {@link #purgeExpired}; integrity uses
 * {@code mi-sha256}.
 */
public class S3ObjectStorageAdapter implements ObjectStorage {

    private static final String META_SHA = "mi-sha256";
    private static final String META_EXPIRES = "mi-expires-at";
    private static final DateTimeFormatter AMAZON_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;
    private final HttpClient tokenFetcher;

    public S3ObjectStorageAdapter(S3Client s3, S3Presigner presigner, String bucket) {
        this(s3, presigner, bucket, HttpClient.newHttpClient());
    }

    S3ObjectStorageAdapter(S3Client s3, S3Presigner presigner, String bucket, HttpClient tokenFetcher) {
        this.s3 = s3;
        this.presigner = presigner;
        this.bucket = bucket;
        this.tokenFetcher = tokenFetcher;
    }

    private static String objectKey(String ownerId, String key) {
        return ObjectKey.requireSafe(ownerId, "ownerId") + "/" + ObjectKey.requireSafe(key, "key");
    }

    @Override
    public StoredObject put(String ownerId, String key, byte[] data, String expectedSha256, Duration retention) {
        if (data == null) {
            throw new StorageException(INVALID_KEY, "data must not be null");
        }
        String owner = ObjectKey.requireSafe(ownerId, "ownerId");
        String name = ObjectKey.requireSafe(key, "key");
        if (expectedSha256 != null && !Checksums.matches(expectedSha256, data)) {
            throw new StorageException(CHECKSUM_MISMATCH, "sha256 does not match content");
        }
        Instant now = Instant.now();
        Instant expiresAt = retention == null ? Instant.MAX : now.plus(retention);
        String sha = Checksums.sha256Hex(data);
        Map<String, String> meta = new HashMap<>();
        meta.put(META_SHA, sha);
        meta.put(META_EXPIRES, String.valueOf(expiresAt.getEpochSecond()));
        s3.putObject(PutObjectRequest.builder().bucket(bucket).key(owner + "/" + name).metadata(meta).build(),
                RequestBody.fromBytes(data));
        return new StoredObject(owner, name, data.length, sha, now, expiresAt);
    }

    @Override
    public byte[] get(String requestingOwnerId, String key) {
        GetObjectRequest req = GetObjectRequest.builder().bucket(bucket).key(objectKey(requestingOwnerId, key)).build();
        try (ResponseInputStream<GetObjectResponse> resp = s3.getObject(req)) {
            byte[] bytes = readAll(resp);
            String storedSha = resp.response().metadata().get(META_SHA);
            if (storedSha != null && !Checksums.matches(storedSha, bytes)) {
                throw new StorageException(CHECKSUM_MISMATCH, "stored object failed integrity check");
            }
            return bytes;
        } catch (S3Exception e) {
            throw mapS3(e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public StoredObject stat(String ownerId, String key) {
        HeadObjectResponse head = head(ownerId, key);
        Map<String, String> meta = head.metadata();
        return new StoredObject(ownerId, key, head.contentLength().intValue(),
                meta.getOrDefault(META_SHA, ""), head.lastModified(), expiresAt(meta));
    }

    @Override
    public boolean exists(String ownerId, String key) {
        try {
            head(ownerId, key);
            return true;
        } catch (StorageException e) {
            return false;
        }
    }

    @Override
    public void delete(String ownerId, String key) {
        head(ownerId, key); // requireOwned: 404 -> NOT_FOUND before deleting
        s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(objectKey(ownerId, key)).build());
    }

    @Override
    public PresignedUrl presignGet(String ownerId, String key, Duration ttl, Instant now) {
        head(ownerId, key); // requireOwned
        GetObjectRequest gor = GetObjectRequest.builder().bucket(bucket).key(objectKey(ownerId, key)).build();
        PresignedGetObjectRequest presigned = presigner.presignGetObject(
                GetObjectPresignRequest.builder().signatureDuration(ttl).getObjectRequest(gor).build());
        String url = presigned.url().toString();
        return new PresignedUrl(url, url, presigned.expiration());
    }

    @Override
    public byte[] getWithToken(String token, Instant now) {
        Instant expiry = expiryOf(token);
        if (expiry != null && !now.isBefore(expiry)) {
            throw new StorageException(EXPIRED, "presign token expired");
        }
        try {
            HttpResponse<byte[]> http = tokenFetcher.send(
                    HttpRequest.newBuilder(URI.create(token)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            int status = http.statusCode();
            if (status == 403 || status == 404) {
                throw new StorageException(status == 403 ? EXPIRED : NOT_FOUND, "presign redemption failed: " + status);
            }
            if (status / 100 != 2) {
                throw new StorageException(NOT_FOUND, "presign redemption failed: " + status);
            }
            return http.body();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new StorageException(NOT_FOUND, "presign redemption interrupted");
        }
    }

    @Override
    public int purgeExpired(Instant now) {
        int purged = 0;
        String continuation = null;
        do {
            ListObjectsV2Request.Builder req = ListObjectsV2Request.builder().bucket(bucket);
            if (continuation != null) {
                req.continuationToken(continuation);
            }
            ListObjectsV2Response page = s3.listObjectsV2(req.build());
            for (S3Object obj : page.contents()) {
                Map<String, String> meta = s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(obj.key()).build())
                        .metadata();
                Instant expires = expiresAt(meta);
                if (!now.isBefore(expires)) {
                    s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(obj.key()).build());
                    purged++;
                }
            }
            continuation = Boolean.TRUE.equals(page.isTruncated()) ? page.nextContinuationToken() : null;
        } while (continuation != null);
        return purged;
    }

    @Override
    public int deleteAllByOwner(String ownerId) {
        String prefix = ObjectKey.requireSafe(ownerId, "ownerId") + "/";
        int deleted = 0;
        String continuation = null;
        do {
            ListObjectsV2Request.Builder req = ListObjectsV2Request.builder().bucket(bucket).prefix(prefix);
            if (continuation != null) {
                req.continuationToken(continuation);
            }
            ListObjectsV2Response page = s3.listObjectsV2(req.build());
            for (S3Object obj : page.contents()) {
                s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(obj.key()).build());
                deleted++;
            }
            continuation = Boolean.TRUE.equals(page.isTruncated()) ? page.nextContinuationToken() : null;
        } while (continuation != null);
        return deleted;
    }

    private HeadObjectResponse head(String ownerId, String key) {
        try {
            return s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(objectKey(ownerId, key)).build());
        } catch (S3Exception e) {
            throw mapS3(e);
        }
    }

    private static StorageException mapS3(S3Exception e) {
        if (e.statusCode() == 404) {
            return new StorageException(NOT_FOUND, "object not found");
        }
        return new StorageException(NOT_FOUND, "storage error: " + e.awsErrorDetails().errorCode());
    }

    private static Instant expiresAt(Map<String, String> meta) {
        String raw = meta.get(META_EXPIRES);
        return raw == null ? Instant.MAX : Instant.ofEpochSecond(Long.parseLong(raw));
    }

    /** Reads the SigV4 expiry (X-Amz-Date + X-Amz-Expires) embedded in a presigned URL, if present. */
    private static Instant expiryOf(String url) {
        String query = Optional.ofNullable(URI.create(url).getRawQuery()).orElse("");
        String date = null;
        long expires = -1;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String k = pair.substring(0, eq);
            String v = pair.substring(eq + 1);
            if ("X-Amz-Date".equals(k)) {
                date = v;
            } else if ("X-Amz-Expires".equals(k)) {
                expires = Long.parseLong(v);
            }
        }
        if (date == null || expires < 0) {
            return null;
        }
        return Instant.from(AMAZON_DATE.parse(date)).plusSeconds(expires);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        return in.readAllBytes();
    }
}
