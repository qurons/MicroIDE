package com.microide.backend.build;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microide.backend.build.api.ArtifactDto;
import com.microide.backend.storage.Checksums;
import com.microide.backend.storage.ObjectStorage;
import com.microide.backend.storage.S3ObjectStorageAdapter;
import com.microide.backend.storage.StorageException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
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
 * MI-114 onto the S3 adapter: drives the real {@link BuildService} artifact lifecycle (create → start →
 * succeed uploads firmware; {@code artifact} reads metadata) through a live {@link S3ObjectStorageAdapter},
 * and downloads the firmware bytes back via the {@link ObjectStorage} port. Uses an in-memory
 * {@link BuildRepository} so no Postgres/Docker is needed — this isolates the BuildService ↔ ObjectStorage(S3)
 * integration (queue/worker behaviour stays covered by the MI-11x tests).
 *
 * <p>Enabled with {@code MICROIDE_IT_S3=true}; S3 connection via env ({@code MICROIDE_S3_ENDPOINT/ACCESS/
 * SECRET/BUCKET}, default http://127.0.0.1:9000). Skipped otherwise so the default suite stays green.
 */
@EnabledIfEnvironmentVariable(named = "MICROIDE_IT_S3", matches = "true")
class BuildArtifactS3IT {

    private static ObjectStorage storage;
    private static BuildService service;

    @BeforeAll
    static void setUp() {
        String endpoint = env("MICROIDE_S3_ENDPOINT", "http://127.0.0.1:9000");
        StaticCredentialsProvider creds = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(env("MICROIDE_S3_ACCESS", "minioadmin"), env("MICROIDE_S3_SECRET", "minioadmin")));
        S3Client s3 = S3Client.builder().endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1).credentialsProvider(creds)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build()).build();
        String bucket = env("MICROIDE_S3_BUCKET", "microide-it");
        try {
            s3.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        } catch (NoSuchBucketException e) {
            try {
                s3.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            } catch (BucketAlreadyOwnedByYouException ignored) {
                // already ours
            }
        }
        S3Presigner presigner = S3Presigner.builder().endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1).credentialsProvider(creds)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build()).build();
        storage = new S3ObjectStorageAdapter(s3, presigner, bucket);
        service = new BuildService(new InMemoryBuildRepository(), storage);
    }

    private static String env(String key, String def) {
        String v = System.getenv(key);
        return (v == null || v.isBlank()) ? def : v;
    }

    private BuildJob succeedBuild(String owner) {
        BuildJob job = service.create(owner, "idem-" + owner + "-" + System.nanoTime(),
                new CreateBuildRequest("arduino:avr:uno", "src/main.ino"));
        service.start(job.id());
        service.succeed(job.id(), firmwareBytes());
        return job;
    }

    private static byte[] firmwareBytes() {
        return "FIRMWARE-BIN-CONTENTS".getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void artifactUploadStatAndDownloadRoundTrip() {
        BuildJob job = succeedBuild("alice");
        ArtifactDto dto = service.artifact("alice", job.id());

        assertEquals("builds/" + job.id() + "/firmware.bin", dto.objectKey());
        assertEquals(firmwareBytes().length, dto.sizeBytes());
        assertEquals(Checksums.sha256Hex(firmwareBytes()), dto.sha256());

        assertTrue(storage.exists("alice", dto.objectKey()), "firmware must be present in the S3 bucket");
        byte[] downloaded = storage.get("alice", dto.objectKey());
        assertArrayEquals(firmwareBytes(), downloaded);
    }

    @Test
    void crossOwnerCannotAccessArtifact() {
        BuildJob job = succeedBuild("carol");
        assertThrows(BuildException.class, () -> service.artifact("mallory", job.id()));
        assertThrows(StorageException.class, () -> storage.get("mallory", "builds/" + job.id() + "/firmware.bin"));
    }

    @Test
    void noArtifactBeforeSucceed() {
        BuildJob job = service.create("dave", "idem-dave", new CreateBuildRequest("esp32:esp32:esp32s3", "src/app.ino"));
        service.start(job.id());
        BuildException e = assertThrows(BuildException.class, () -> service.artifact("dave", job.id()));
        assertEquals(BuildException.Kind.NOT_FOUND, e.kind());
    }
}
