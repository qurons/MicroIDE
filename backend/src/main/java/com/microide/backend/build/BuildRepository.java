package com.microide.backend.build;

import java.util.List;
import java.util.Optional;

/** Persistence port for build jobs + logs (MI-114). In-memory for the PoC; DB-backed implementation in MI-110/113. */
public interface BuildRepository {

    void save(BuildJob job);

    Optional<BuildJob> find(String id);

    Optional<BuildJob> findByIdempotencyKey(String ownerId, String idempotencyKey);

    /** Appends a log line; the store assigns a monotonic, per-build sequence id (MI-115). */
    void appendLog(String buildId, String level, String message);

    List<BuildLog> logs(String buildId);

    /** Log lines with sequence id greater than {@code afterSeq} — used for SSE reconnect/replay (MI-115). */
    List<BuildLog> logsSince(String buildId, long afterSeq);

    default List<BuildJob> listByOwner(String ownerId, int limit) {
        return List.of();
    }

    default List<BuildJob> listRecent(int limit) {
        return List.of();
    }
}
