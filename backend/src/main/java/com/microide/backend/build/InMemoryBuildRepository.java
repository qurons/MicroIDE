package com.microide.backend.build;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory {@link BuildRepository} for the MI-114/MI-115 PoC (no durability; replaced by DB in MI-110/113).
 * Logs are stored in a bounded ring per build (retention) with a monotonic sequence id that keeps increasing
 * even after eviction — so an SSE client reconnecting with {@code Last-Event-ID} can resume exactly where it
 * left off and de-duplicate by sequence.
 */
public class InMemoryBuildRepository implements BuildRepository {

    private static final int MAX_LOGS_PER_BUILD = 1000;

    private final Map<String, BuildJob> jobs = new ConcurrentHashMap<>();
    private final Map<String, String> idempotency = new ConcurrentHashMap<>();
    private final Map<String, LogStream> logStreams = new ConcurrentHashMap<>();

    private static final class LogStream {
        final Deque<BuildLog> entries = new ArrayDeque<>();
        long nextSeq = 0;
    }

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
    public synchronized void appendLog(String buildId, String level, String message) {
        LogStream stream = logStreams.computeIfAbsent(buildId, k -> new LogStream());
        stream.entries.addLast(new BuildLog(stream.nextSeq++, java.time.Instant.now(), level, message));
        while (stream.entries.size() > MAX_LOGS_PER_BUILD) {
            stream.entries.removeFirst();
        }
    }

    @Override
    public List<BuildLog> logs(String buildId) {
        LogStream stream = logStreams.get(buildId);
        return stream == null ? List.of() : List.copyOf(stream.entries);
    }

    @Override
    public List<BuildLog> logsSince(String buildId, long afterSeq) {
        LogStream stream = logStreams.get(buildId);
        if (stream == null) {
            return List.of();
        }
        List<BuildLog> result = new ArrayList<>();
        for (BuildLog log : stream.entries) {
            if (log.seq() > afterSeq) {
                result.add(log);
            }
        }
        return result;
    }

    @Override
    public List<BuildJob> listByOwner(String ownerId, int limit) {
        return jobs.values().stream()
                .filter(j -> ownerId.equals(j.ownerId()))
                .sorted(Comparator.comparing(BuildJob::createdAt).reversed())
                .limit(Math.max(1, limit))
                .toList();
    }

    @Override
    public List<BuildJob> listRecent(int limit) {
        return jobs.values().stream()
                .sorted(Comparator.comparing(BuildJob::createdAt).reversed())
                .limit(Math.max(1, limit))
                .toList();
    }
}
