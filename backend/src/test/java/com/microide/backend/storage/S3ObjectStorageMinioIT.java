package com.microide.backend.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Live MinIO round-trip for {@link S3ObjectStorageAdapter} (MI-104-full). Gated on {@code -Dmicroide.it.s3=true}
 * because this dev machine cannot reach Docker Hub to pull {@code minio/minio}; enable it in an environment
 * with the image available (mirrors how MI-101 runs a real PostgreSQL container).
 */
@EnabledIfSystemProperty(named = "microide.it.s3", matches = "true")
class S3ObjectStorageMinioIT {

    private static final String BUCKET = "microide";
    private static GenericContainer<?> minio;
    private static S3ObjectStorageAdapter storage;

    @BeforeAll
    static void startMinio() {
        minio = new GenericContainer<>(DockerImageName.parse("minio/minio:latest"))
                .withCommand("server /data")
                .withEnv("MINIO_ROOT_USER", "minioadmin")
                .withEnv("MINIO_ROOT_PASSWORD", "minioadmin")
                .withExposedPorts(9000)
                .waitingFor(Wait.forHttp("/minio/health/live").forPort(9000).forStatusCode(200));
        minio.start();
        String endpoint = "http://" + minio.getHost() + ":" + minio.getMappedPort(9000);
        StaticCredentialsProvider creds =
                StaticCredentialsProvider.create(AwsBasicCredentials.create("minioadmin", "minioadmin"));
        S3Client s3 = S3Client.builder().endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1).credentialsProvider(creds)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build()).build();
        s3.createBucket(CreateBucketRequest.builder().bucket(BUCKET).build());
        S3Presigner presigner = S3Presigner.builder().endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1).credentialsProvider(creds).build();
        storage = new S3ObjectStorageAdapter(s3, presigner, BUCKET);
    }

    @AfterAll
    static void stopMinio() {
        if (minio != null) {
            minio.stop();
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
        assertArrayEquals(data, storage.getWithToken(url.token(), Instant.now()));

        assertThrows(StorageException.class, () -> storage.get("mallory", "artifact/firmware.bin"));

        storage.delete("alice", "artifact/firmware.bin");
        assertTrue(!storage.exists("alice", "artifact/firmware.bin"));
    }

    @Test
    void liveRetentionPurge() {
        byte[] data = "ephemeral".getBytes(StandardCharsets.UTF_8);
        storage.put("bob", "tmp/x.bin", data, Checksums.sha256Hex(data), Duration.ofSeconds(1));
        sleep(1500);
        int purged = storage.purgeExpired(Instant.now());
        assertTrue(purged >= 1, "expected the expired object to be purged");
        assertTrue(!storage.exists("bob", "tmp/x.bin"));
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
