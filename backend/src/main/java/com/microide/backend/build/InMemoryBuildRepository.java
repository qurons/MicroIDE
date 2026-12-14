package com.microide.backend.build;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory {@link BuildRepository} for the MI-114 PoC (no durability; replaced by DB in MI-110/113). */
public class InMemoryBuildRepository implements BuildRepository {

    private final Map<String, BuildJob> jobs = new ConcurrentHashMap<>();
    private final Map<String, String> idempotency = new ConcurrentHashMap<>();
    private final Map<String, List<BuildLog>> logs = new ConcurrentHashMap<>();

    @Override
    public void save(BuildJob job) {
        jobs.put(job.id(), job);
        if (job.idempotencyKey() != null && !job.idempotencyKey().isBlank()) {
            idempotency.put(job.ownerId() + "|" + job.idempotencyKey(), job.id());
        }
    }

    @Override
    public Optional<BuildJob> find(String id) {
        return Optional.ofNullable(jobs.get(id));
    }

    @Override
    public Optional<BuildJob> findByIdempotencyKey(String ownerId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return Optional.empty();
        }
        String id = idempotency.get(ownerId + "|" + idempotencyKey);
        return id == null ? Optional.empty() : find(id);
    }

    @Override
    public void appendLog(String buildId, BuildLog log) {
        logs.computeIfAbsent(buildId, k -> Collections.synchronizedList(new ArrayList<>())).add(log);
    }

    @Override
    public List<BuildLog> logs(String buildId) {
        List<BuildLog> list = logs.get(buildId);
        if (list == null) {
            return List.of();
        }
        synchronized (list) {
            return List.copyOf(list);
        }
    }
}
