package com.microide.backend.build;

import com.microide.backend.build.api.ArtifactDto;
import com.microide.backend.catalog.BoardCatalog;
import com.microide.backend.shared.observability.BuildMetrics;
import com.microide.backend.shared.web.CorrelationIds;
import com.microide.backend.storage.ObjectStorage;
import com.microide.backend.storage.StoredObject;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import static com.microide.backend.build.BuildException.Kind.INVALID_TRANSITION;
import static com.microide.backend.build.BuildException.Kind.NOT_FOUND;
import static com.microide.backend.build.BuildException.Kind.VALIDATION;

/**
 * Build orchestration API service (MI-114): create (idempotent), read, cancel, logs and artifact metadata,
 * with ownership checks. Backed by an in-memory repository + the MI-104 {@link ObjectStorage} for artifacts.
 * The worker-driven transitions ({@link #start}, {@link #succeed}, {@link #fail}) stand in for the real
 * MI-113 queue/worker; the durable state machine is MI-110.
 */
@Service
public class BuildService {

    private static final Duration ARTIFACT_RETENTION = Duration.ofDays(30);
    private static final Duration SOURCE_RETENTION = Duration.ofHours(24);
    private static final int MAX_SOURCE_BYTES = 5 * 1024 * 1024;

    private final BuildRepository repository;
    private final ObjectStorage storage;
    private final BuildMetrics metrics;

    public BuildService(BuildRepository repository, ObjectStorage storage) {
        this(repository, storage, new BuildMetrics());
    }

    @Autowired
    public BuildService(BuildRepository repository, ObjectStorage storage, BuildMetrics metrics) {
        this.repository = repository;
        this.storage = storage;
        this.metrics = metrics;
    }

    public record SourceSnapshotDto(String sourceRef, long sizeBytes, String sha256) {
    }

    /** Uploads an immutable ZIP snapshot of the user's project workspace to S3 (P0-01 / P2-03). */
    public SourceSnapshotDto uploadSource(String ownerId, byte[] zipBytes) {
        if (zipBytes == null || zipBytes.length == 0) {
            throw new BuildException(VALIDATION, "source archive must not be empty");
        }
        if (zipBytes.length > MAX_SOURCE_BYTES) {
            throw new BuildException(VALIDATION, "source archive exceeds 5 MiB limit");
        }
        if (zipBytes.length < 4 || zipBytes[0] != 'P' || zipBytes[1] != 'K' || zipBytes[2] != 3 || zipBytes[3] != 4) {
            throw new BuildException(VALIDATION, "source archive must be a valid ZIP");
        }
        String key = "sources/" + UUID.randomUUID() + ".zip";
        StoredObject stored = storage.put(ownerId, key, zipBytes, null, SOURCE_RETENTION);
        return new SourceSnapshotDto(stored.key(), stored.sizeBytes(), stored.sha256());
    }

    public BuildJob create(String ownerId, String idempotencyKey, CreateBuildRequest request) {
        if (request == null || isBlank(request.boardFqbn())) {
            throw new BuildException(VALIDATION, "boardFqbn is required");
        }
        validateBoardFqbn(request.boardFqbn());
        if (isBlank(request.sourceRef())) {
            throw new BuildException(VALIDATION, "sourceRef is required");
        }
        validateSourceRef(request.sourceRef());
        Optional<BuildJob> existing = repository.findByIdempotencyKey(ownerId, idempotencyKey);
        if (existing.isPresent()) {
            return existing.get();
        }
        String cid = MDC.get(CorrelationIds.MDC_KEY);
        BuildJob job = new BuildJob(UUID.randomUUID().toString(), ownerId, request.boardFqbn(), request.sourceRef(),
                BuildStatus.QUEUED, idempotencyKey, Instant.now(), null, null, null, null,
                request.lockedDependencies(), cid);
        repository.save(job);
        metrics.recordCreated();
        appendLog(job.id(), "INFO", "build queued");
        return job;
    }

    public BuildJob get(String ownerId, String id) {
        return requireOwned(ownerId, id);
    }

    public List<BuildJob> listForOwner(String ownerId, int limit) {
        return repository.listByOwner(ownerId, limit);
    }

    public BuildJob cancel(String ownerId, String id) {
        BuildJob job = requireOwned(ownerId, id);
        if (job.status().isTerminal()) {
            throw new BuildException(INVALID_TRANSITION, "cannot cancel a " + job.status() + " build");
        }
        BuildJob cancelled = job.withStatus(BuildStatus.CANCELLED, Instant.now());
        repository.save(cancelled);
        metrics.recordCompleted("cancelled", elapsed(job.startedAt(), cancelled.finishedAt()));
        appendLog(id, "WARN", "build cancelled");
        return cancelled;
    }

    // ---- worker-driven transitions (stand-ins for MI-113) ----

    public BuildJob start(String id) {
        BuildJob job = requireById(id);
        if (job.status() != BuildStatus.QUEUED) {
            throw new BuildException(INVALID_TRANSITION, "cannot start a " + job.status() + " build");
        }
        BuildJob running = job.withStatus(BuildStatus.RUNNING, Instant.now());
        repository.save(running);
        appendLog(id, "INFO", "build started");
        return running;
    }

    public boolean isCancelled(String id) {
        return repository.find(id).map(j -> j.status() == BuildStatus.CANCELLED).orElse(false);
    }

    public BuildJob succeed(String id, byte[] artifact) {
        BuildJob job = requireById(id);
        if (job.status() == BuildStatus.CANCELLED) {
            return job;
        }
        if (job.status() != BuildStatus.RUNNING) {
            throw new BuildException(INVALID_TRANSITION, "cannot succeed a " + job.status() + " build");
        }
        StoredObject stored = storage.put(job.ownerId(), artifactKey(id), artifact, null, ARTIFACT_RETENTION);
        BuildJob done = job.withArtifact(stored.key(), Instant.now());
        repository.save(done);
        metrics.recordCompleted("succeeded", elapsed(job.startedAt(), done.finishedAt()));
        appendLog(id, "INFO", "build succeeded");
        return done;
    }

    public BuildJob fail(String id, String error) {
        BuildJob job = requireById(id);
        if (job.status().isTerminal()) {
            throw new BuildException(INVALID_TRANSITION, "build already " + job.status());
        }
        Instant now = Instant.now();
        BuildJob failed = new BuildJob(job.id(), job.ownerId(), job.boardFqbn(), job.sourceRef(), BuildStatus.FAILED,
                job.idempotencyKey(), job.createdAt(), job.startedAt(), now, null, error,
                job.lockedDependencies(), job.correlationId());
        repository.save(failed);
        metrics.recordCompleted("failed", elapsed(job.startedAt(), now));
        appendLog(id, "ERROR", "build failed");
        return failed;
    }

    private static Duration elapsed(Instant start, Instant end) {
        if (start == null || end == null || end.isBefore(start)) {
            return Duration.ZERO;
        }
        return Duration.between(start, end);
    }

    public List<BuildLog> logs(String ownerId, String id) {
        requireOwned(ownerId, id);
        return repository.logs(id);
    }

    public ArtifactDto artifact(String ownerId, String id) {
        BuildJob job = requireOwned(ownerId, id);
        if (job.status() != BuildStatus.SUCCEEDED || job.artifactObjectId() == null) {
            throw new BuildException(NOT_FOUND, "no artifact for this build");
        }
        StoredObject stored = storage.stat(job.ownerId(), artifactKey(id));
        return new ArtifactDto(id, stored.key(), stored.sizeBytes(), stored.sha256(), stored.expiresAt());
    }

    /** Downloads the compiled firmware binary + SHA-256 checksum for an owned succeeded build (MI-114/MI-118). */
    public ArtifactContent downloadArtifact(String ownerId, String id) {
        BuildJob job = requireOwned(ownerId, id);
        if (job.status() != BuildStatus.SUCCEEDED || job.artifactObjectId() == null) {
            throw new BuildException(NOT_FOUND, "no artifact for this build");
        }
        String key = artifactKey(id);
        StoredObject meta = storage.stat(job.ownerId(), key);
        byte[] bytes = storage.get(job.ownerId(), key);
        return new ArtifactContent(bytes, meta.sha256());
    }

    public record ArtifactContent(byte[] bytes, String sha256) {
    }

    public void appendLog(String id, String level, String message) {
        repository.appendLog(id, level, message);
    }

    private static String artifactKey(String id) {
        return "builds/" + id + "/firmware.bin";
    }

    private BuildJob requireById(String id) {
        return repository.find(id).orElseThrow(() -> new BuildException(NOT_FOUND, "build not found"));
    }

    private BuildJob requireOwned(String ownerId, String id) {
        BuildJob job = requireById(id);
        if (!job.ownerId().equals(ownerId)) {
            throw new BuildException(NOT_FOUND, "build not found"); // no existence leak across owners
        }
        return job;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** Validates FQBN against the curated BoardCatalog and restricts optional 4th-segment board menu flags (P2-04). */
    private static void validateBoardFqbn(String fqbn) {
        String trimmed = fqbn.trim();
        String[] parts = trimmed.split(":", -1);
        if (parts.length < 3 || parts.length > 4) {
            throw new BuildException(VALIDATION, "boardFqbn must have format vendor:arch:board[:options]");
        }
        String baseFqbn = parts[0] + ":" + parts[1] + ":" + parts[2];
        if (BoardCatalog.findByFqbn(baseFqbn).isEmpty()) {
            throw new BuildException(VALIDATION, "unsupported boardFqbn: " + baseFqbn);
        }
        if (parts.length == 4 && !parts[3].matches("[A-Za-z0-9_=,.-]{1,128}")) {
            throw new BuildException(VALIDATION, "boardFqbn contains unsafe option characters");
        }
    }

    private static void validateSourceRef(String ref) {
        if (ref.length() > 512
                || ref.contains("|")
                || ref.contains("..")
                || ref.contains("\\")
                || ref.startsWith("/")
                || ref.chars().anyMatch(ch -> ch < 32)) {
            throw new BuildException(VALIDATION, "sourceRef must be a safe opaque object key");
        }
    }
}
