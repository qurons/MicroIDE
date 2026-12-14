package com.microide.backend.project;

import com.microide.backend.auth.AccessControl;
import com.microide.backend.auth.AuthPrincipal;
import com.microide.backend.storage.Checksums;
import com.microide.backend.storage.ObjectStorage;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Project CRUD + source-object management (MI-140). Every access is ownership-checked via
 * {@link AccessControl} (a foreign project surfaces as 404, not 403, so existence is not leaked); source
 * uploads verify the client-declared SHA-256 before storing in {@link ObjectStorage}, and downloads re-check
 * the stored digest for integrity.
 */
public class ProjectService {

    private static final Duration SOURCE_RETENTION = Duration.ofDays(90);

    private final ProjectRepository repository;
    private final ObjectStorage storage;
    private final AccessControl accessControl;

    public ProjectService(ProjectRepository repository, ObjectStorage storage, AccessControl accessControl) {
        this.repository = repository;
        this.storage = storage;
        this.accessControl = accessControl;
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
        String actual = Checksums.sha256Hex(content);
        if (expectedSha256 != null && !Checksums.matches(expectedSha256, content)) {
            throw new InvalidChecksumException();
        }
        String key = sourceKey(id);
        storage.put(project.ownerId(), key, content, null, SOURCE_RETENTION);
        repository.updateSource(id, actual, key);
        return requireVisible(principal, id);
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
}
