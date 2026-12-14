package com.microide.backend.build;

import java.util.List;
import java.util.Optional;

/** Persistence port for build jobs + logs (MI-114). In-memory for the PoC; DB-backed implementation in MI-110/113. */
public interface BuildRepository {

    void save(BuildJob job);

    Optional<BuildJob> find(String id);

    Optional<BuildJob> findByIdempotencyKey(String ownerId, String idempotencyKey);

    void appendLog(String buildId, BuildLog log);

    List<BuildLog> logs(String buildId);
}
