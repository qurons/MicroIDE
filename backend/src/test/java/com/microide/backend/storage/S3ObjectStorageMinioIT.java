package com.microide.backend.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Live S3 round-trip for {@link S3ObjectStorageAdapter} (MI-104-full) against a running MinIO / S3-compatible
 * endpoint. Enabled with {@code MICROIDE_IT_S3=true}; connection via env vars (no secrets in the repo):
 * {@code MICROIDE_S3_ENDPOINT} (default http://localhost:9000), {@code MICROIDE_S3_ACCESS} /
 * {@code MICROIDE_S3_SECRET} (default minioadmin), {@code MICROIDE_S3_BUCKET} (default microide-it).
 */
@EnabledIfEnvironmentVariable(named = "MICROIDE_IT_S3", matches = "true")
class S3ObjectStorageMinioIT {

    private static S3ObjectStorageAdapter storage;
    private static String bucket;

    @BeforeAll
    static void connect() {
        String endpoint = env("MICROIDE_S3_ENDPOINT", "http://localhost:9000");
        String access = env("MICROIDE_S3_ACCESS", "minioadmin");
        String secret = env("MICROIDE_S3_SECRET", "minioadmin");
        bucket = env("MICROIDE_S3_BUCKET", "microide-it");

        StaticCredentialsProvider creds = StaticCredentialsProvider.create(AwsBasicCredentials.create(access, secret));
        S3Client s3 = S3Client.builder().endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1).credentialsProvider(creds)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
        ensureBucket(s3, bucket);
        S3Presigner presigner = S3Presigner.builder().endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1).credentialsProvider(creds)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
        storage = new S3ObjectStorageAdapter(s3, presigner, bucket);
    }

    private static void ensureBucket(S3Client s3, String name) {
        try {
            s3.headBucket(HeadBucketRequest.builder().bucket(name).build());
        } catch (NoSuchBucketException e) {
            try {
                s3.createBucket(CreateBucketRequest.builder().bucket(name).build());
            } catch (BucketAlreadyOwnedByYouException ignored) {
                // created concurrently / already ours
            }
        }
    }

    private static String env(String key, String def) {
        String v = System.getenv(key);
        return (v == null || v.isBlank()) ? def : v;
    }

    @AfterAll
    static void cleanup() {
        // Objects are owner-namespaced; purge via the adapter to avoid leaving test data behind.
        if (storage != null) {
            storage.purgeExpired(Instant.MAX);
        }
    }

    @Test
    void livePutGetPresignRoundTrip() {
        byte[] data = "real-minio-bytes".getBytes(StandardCharsets.UTF_8);
        String sha = Checksums.sha256Hex(data);
        StoredObject stored = storage.put("alice", "artifact/firmware.bin", data, sha, Duration.ofDays(1));
        assertEquals(sha, stored.sha256());
        assertArrayEquals(data, storage.get("alice", "artifact/firmware.bin"));
        assertTrue(storage.exists("alice", "artifact/firmware.bin"));
        assertEquals(data.length, storage.stat("alice", "artifact/firmware.bin").sizeBytes());

        PresignedUrl url = storage.presignGet("alice", "artifact/firmware.bin", Duration.ofMinutes(5), Instant.now());
        assertTrue(url.url().contains("X-Amz-Signature"));
        assertArrayEquals(data, storage.getWithToken(url.token(), Instant.now()));

        assertThrows(StorageException.class, () -> storage.get("mallory", "artifact/firmware.bin"));

        storage.delete("alice", "artifact/firmware.bin");
        assertFalse(storage.exists("alice", "artifact/firmware.bin"));
    }

    @Test
    void liveRetentionPurge() {
        byte[] data = "ephemeral".getBytes(StandardCharsets.UTF_8);
        storage.put("bob", "tmp/x.bin", data, Checksums.sha256Hex(data), Duration.ofSeconds(1));
        sleep(1600);
        int purged = storage.purgeExpired(Instant.now());
        assertTrue(purged >= 1, "expected the expired object to be purged");
        assertFalse(storage.exists("bob", "tmp/x.bin"));
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
