package com.microide.backend.project;

import com.microide.backend.audit.AuditEvent;
import com.microide.backend.audit.AuditLogger;
import com.microide.backend.auth.AccessControl;
import com.microide.backend.auth.AuthPrincipal;
import com.microide.backend.storage.Checksums;
import com.microide.backend.storage.ObjectStorage;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Project CRUD + source-object management + version history / restore-as-copy (MI-140 / MI-142). Every access
 * is ownership-checked via {@link AccessControl} (a foreign project surfaces as 404, not 403, so existence is
 * not leaked); source uploads verify SHA-256 and record an immutable snapshot for version history.
 */
public class ProjectService {

    private static final Duration SOURCE_RETENTION = Duration.ofDays(90);
    private static final int MAX_PROJECT_SOURCE_BYTES = 10 * 1024 * 1024; // 10 MiB ceiling (P2-03)

    private final ProjectRepository repository;
    private final ObjectStorage storage;
    private final AccessControl accessControl;
    private final AuditLogger audit;

    public ProjectService(ProjectRepository repository, ObjectStorage storage, AccessControl accessControl) {
        this(repository, storage, accessControl, new AuditLogger());
    }

    public ProjectService(
            ProjectRepository repository,
            ObjectStorage storage,
            AccessControl accessControl,
            AuditLogger audit) {
        this.repository = repository;
        this.storage = storage;
        this.accessControl = accessControl;
        this.audit = audit;
    }

    public Project create(AuthPrincipal principal, String name, String boardFqbn) {
        return repository.create(UUID.randomUUID(), principal.userId(), name, boardFqbn);
    }

    public List<Project> list(AuthPrincipal principal) {
        return repository.listByOwner(principal.userId());
    }

    public Project get(AuthPrincipal principal, UUID id) {
        return requireVisible(principal, id);
    }

    public Project update(AuthPrincipal principal, UUID id, String name, String boardFqbn) {
        requireVisible(principal, id);
        repository.update(id, name, boardFqbn);
        return requireVisible(principal, id);
    }

    public void delete(AuthPrincipal principal, UUID id) {
        requireVisible(principal, id);
        repository.delete(id);
    }

    public Project uploadSource(AuthPrincipal principal, UUID id, byte[] content, String expectedSha256) {
        Project project = requireVisible(principal, id);
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("Project source payload must not be empty.");
        }
        if (content.length > MAX_PROJECT_SOURCE_BYTES) {
            throw new IllegalArgumentException("Project source payload exceeds 10 MiB limit.");
        }
        String actual = Checksums.sha256Hex(content);
        if (expectedSha256 != null && !Checksums.matches(expectedSha256, content)) {
            throw new InvalidChecksumException();
        }
        String key = sourceKey(id);
        storage.put(project.ownerId(), key, content, null, SOURCE_RETENTION);
        repository.updateSource(id, actual, key);
        Project updated = requireVisible(principal, id);

        String snapKey = snapshotKey(id, updated.version());
        storage.put(project.ownerId(), snapKey, content, null, SOURCE_RETENTION);
        repository.recordSnapshot(UUID.randomUUID(), id, updated.version(), actual, snapKey, content.length);
        return updated;
    }

    /** Lists immutable source snapshots for an owned project, newest version first (MI-142). */
    public List<ProjectSnapshotRecord> listVersions(AuthPrincipal principal, UUID id) {
        requireVisible(principal, id);
        return repository.listSnapshots(id);
    }

    /**
     * Restores an older snapshot as a brand-new project copy without mutating the original project (MI-142),
     * recording a security audit event via {@link AuditLogger}.
     */
    public Project restoreVersionAsCopy(AuthPrincipal principal, UUID sourceProjectId, long version, String copyName) {
        Project original = requireVisible(principal, sourceProjectId);
        ProjectSnapshotRecord snapshot = repository.findSnapshot(sourceProjectId, version)
                .orElseThrow(ProjectNotFoundException::new);
        byte[] content = storage.get(original.ownerId(), snapshot.sourceObjectKey());
        if (!Checksums.matches(snapshot.sourceSha256(), content)) {
            throw new InvalidChecksumException();
        }
        String name = (copyName == null || copyName.isBlank())
                ? original.name() + " (v" + version + " copy)"
                : copyName.trim();
        Project created = repository.create(UUID.randomUUID(), principal.userId(), name, original.boardFqbn());
        Project populated = uploadSource(principal, created.id(), content, snapshot.sourceSha256());
        audit.record(
                principal.userId(),
                "project.version.restore_copy",
                "project",
                populated.id().toString(),
                AuditEvent.AuditOutcome.SUCCESS);
        return populated;
    }

    public byte[] downloadSource(AuthPrincipal principal, UUID id) {
        Project project = requireVisible(principal, id);
        if (project.sourceObjectKey() == null) {
            throw new ProjectNotFoundException();
        }
        byte[] content = storage.get(project.ownerId(), project.sourceObjectKey());
        if (project.sourceSha256() != null && !Checksums.matches(project.sourceSha256(), content)) {
            throw new InvalidChecksumException();
        }
        return content;
    }

    private Project requireVisible(AuthPrincipal principal, UUID id) {
        Project project = repository.find(id).orElseThrow(ProjectNotFoundException::new);
        if (!principal.isAdmin() && !project.ownerId().equals(principal.userId())) {
            throw new ProjectNotFoundException(); // no existence leak
        }
        return project;
    }

    static String sourceKey(UUID id) {
        return "projects/" + id + "/source.zip";
    }

    static String snapshotKey(UUID id, long version) {
        return "projects/" + id + "/snapshots/v" + version + ".zip";
    }
}
