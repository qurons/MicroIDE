package com.microide.backend.project;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microide.backend.auth.AccessControl;
import com.microide.backend.auth.AuthPrincipal;
import com.microide.backend.auth.Role;
import com.microide.backend.storage.Checksums;
import com.microide.backend.storage.ObjectStorage;
import com.microide.backend.storage.S3ObjectStorageAdapter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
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
 * MI-114/MI-140 onto the S3 adapter: drives the real {@link ProjectService} source upload/download flow
 * through a live {@link S3ObjectStorageAdapter} (AWS SDK v2) against a running MinIO / S3-compatible endpoint.
 * The project repository is an in-memory stand-in (its DB behaviour is covered by {@code ProjectApiIT}), so this
 * test isolates the ProjectService ↔ ObjectStorage(S3) integration and needs no Docker/Postgres.
 *
 * <p>Enabled with {@code MICROIDE_IT_S3=true}; S3 connection via env ({@code MICROIDE_S3_ENDPOINT/ACCESS/
 * SECRET/BUCKET}, default localhost:9000). Skipped otherwise so the default suite stays green.
 */
@EnabledIfEnvironmentVariable(named = "MICROIDE_IT_S3", matches = "true")
class ProjectSourceS3IT {

    private static ObjectStorage storage;
    private static ProjectService service;

    @BeforeAll
    static void setUp() {
        String endpoint = env("MICROIDE_S3_ENDPOINT", "http://localhost:9000");
        StaticCredentialsProvider creds =
                StaticCredentialsProvider.create(AwsBasicCredentials.create(
                        env("MICROIDE_S3_ACCESS", "minioadmin"), env("MICROIDE_S3_SECRET", "minioadmin")));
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
        service = new ProjectService(new InMemoryProjects(), storage, new AccessControl());
    }

    private static String env(String key, String def) {
        String v = System.getenv(key);
        return (v == null || v.isBlank()) ? def : v;
    }

    @Test
    void sourceUploadDownloadRoundTripsThroughS3() {
        AuthPrincipal alice = new AuthPrincipal("alice", Set.of(Role.USER));
        Project created = service.create(alice, "Blink", "arduino:avr:uno");

        byte[] archive = "PK-source-through-s3".getBytes(StandardCharsets.UTF_8);
        String sha = Checksums.sha256Hex(archive);
        Project uploaded = service.uploadSource(alice, created.id(), archive, sha);
        assertEquals(sha, uploaded.sourceSha256());
        assertEquals(ProjectService.sourceKey(created.id()), uploaded.sourceObjectKey());

        // physically present in the S3/MinIO bucket under the owner-namespaced key
        assertTrue(storage.exists("alice", ProjectService.sourceKey(created.id())));

        byte[] downloaded = service.downloadSource(alice, created.id());
        assertArrayEquals(archive, downloaded);
    }

    @Test
    void wrongChecksumRejectedBeforeS3Write() {
        AuthPrincipal alice = new AuthPrincipal("alice", Set.of(Role.USER));
        Project created = service.create(alice, "Bad", "arduino:avr:uno");
        byte[] archive = "x".getBytes(StandardCharsets.UTF_8);
        assertThrows(InvalidChecksumException.class,
                () -> service.uploadSource(alice, created.id(), archive, "deadbeef"));
    }

    @Test
    void crossOwnerCannotDownloadSource() {
        AuthPrincipal owner = new AuthPrincipal("owner-" + UUID.randomUUID(), Set.of(Role.USER));
        Project created = service.create(owner, "Private", "esp32:esp32:esp32s3");
        byte[] archive = "secret".getBytes(StandardCharsets.UTF_8);
        service.uploadSource(owner, created.id(), archive, Checksums.sha256Hex(archive));

        AuthPrincipal stranger = new AuthPrincipal("mallory", Set.of(Role.USER));
        assertThrows(ProjectNotFoundException.class, () -> service.downloadSource(stranger, created.id()));
    }

    /** In-memory {@link ProjectRepository} stand-in so the test exercises only the ProjectService ↔ S3 path. */
    private static final class InMemoryProjects extends ProjectRepository {
        private final Map<UUID, Project> rows = new HashMap<>();

        InMemoryProjects() {
            super(null);
        }

        @Override
        public Project create(UUID id, String ownerId, String name, String boardFqbn) {
            Instant now = Instant.now();
            Project p = new Project(id, ownerId, name, boardFqbn, null, null, 1L, now, now);
            rows.put(id, p);
            return p;
        }

        @Override
        public Optional<Project> find(UUID id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public List<Project> listByOwner(String ownerId) {
            return rows.values().stream().filter(p -> p.ownerId().equals(ownerId)).toList();
        }

        @Override
        public void update(UUID id, String name, String boardFqbn) {
            Project p = rows.get(id);
            rows.put(id, new Project(p.id(), p.ownerId(), name, boardFqbn, p.sourceSha256(), p.sourceObjectKey(),
                    p.version() + 1, p.createdAt(), Instant.now()));
        }

        @Override
        public void updateSource(UUID id, String sha256, String objectKey) {
            Project p = rows.get(id);
            rows.put(id, new Project(p.id(), p.ownerId(), p.name(), p.boardFqbn(), sha256, objectKey,
                    p.version() + 1, p.createdAt(), Instant.now()));
        }

        @Override
        public void delete(UUID id) {
            rows.remove(id);
        }

        private final java.util.List<ProjectSnapshotRecord> snapshots = new java.util.ArrayList<>();

        @Override
        public ProjectSnapshotRecord recordSnapshot(
                UUID snapshotId, UUID projectId, long version, String sha256, String objectKey, long sizeBytes) {
            ProjectSnapshotRecord rec = new ProjectSnapshotRecord(
                    snapshotId, projectId, version, sha256, objectKey, sizeBytes, Instant.now());
            snapshots.add(rec);
            return rec;
        }

        @Override
        public List<ProjectSnapshotRecord> listSnapshots(UUID projectId) {
            return snapshots.stream().filter(s -> s.projectId().equals(projectId)).toList();
        }

        @Override
        public Optional<ProjectSnapshotRecord> findSnapshot(UUID projectId, long version) {
            return snapshots.stream()
                    .filter(s -> s.projectId().equals(projectId) && s.version() == version)
                    .findFirst();
        }
    }
}
