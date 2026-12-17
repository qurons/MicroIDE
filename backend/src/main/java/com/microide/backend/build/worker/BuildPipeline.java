package com.microide.backend.build.worker;

import com.microide.backend.build.BuildJob;
import com.microide.backend.build.BuildService;
import com.microide.backend.build.BuildStatus;
import com.microide.backend.build.CreateBuildRequest;
import com.microide.backend.build.worker.isolation.EphemeralWorkspace;
import com.microide.backend.queue.Job;
import com.microide.backend.queue.JobQueue;
import com.microide.backend.shared.web.CorrelationIds;
import com.microide.backend.storage.Checksums;
import com.microide.backend.storage.ObjectStorage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.slf4j.MDC;

/**
 * Hardened build pipeline connecting API, queue, isolated ephemeral workspace, S3 object storage, and
 * {@link Compiler} (P0-01 / P1-05 / P1-06 / P1-08 / P1-09).
 *
 * <p>Security & correctness invariants:
 * <ul>
 *   <li>{@code sourceRef} is strictly resolved as an owner-scoped object key in {@link ObjectStorage} — never as a local filesystem path.</li>
 *   <li>Missing source objects fail terminally with {@code SOURCE_NOT_FOUND}; never silently substituted with a starter sketch.</li>
 *   <li>ZIP extraction preserves relative directory structure and enforces per-entry, total-byte, depth, count, duplicate-path, and traversal limits.</li>
 *   <li>Cancellation is checked before and after compilation; deterministic compiler errors move the queue item directly to {@code DEAD}.</li>
 * </ul>
 */
public class BuildPipeline {

    static final Duration DEFAULT_LEASE = Duration.ofMinutes(5);
    static final int DEFAULT_MAX_ATTEMPTS = 3;
    private static final int MAX_ZIP_ENTRIES = 200;
    private static final int MAX_ZIP_ENTRY_BYTES = 2 * 1024 * 1024;
    private static final int MAX_ZIP_TOTAL_BYTES = 10 * 1024 * 1024;
    private static final int MAX_ZIP_DEPTH = 8;
    private static final Duration METADATA_RETENTION = Duration.ofDays(30);

    private final BuildService builds;
    private final JobQueue queue;
    private final Compiler compiler;
    private final ObjectStorage storage;
    private final String workerId;

    public BuildPipeline(
            BuildService builds,
            JobQueue queue,
            Compiler compiler,
            ObjectStorage storage,
            String workerId) {
        this.builds = builds;
        this.queue = queue;
        this.compiler = compiler;
        this.storage = storage;
        this.workerId = workerId;
    }

    /** Submits a build: creates the {@link BuildJob} and enqueues a job for a worker to claim. */
    public String submit(String ownerId, CreateBuildRequest request, String idempotencyKey, Instant now) {
        BuildJob job = builds.create(ownerId, idempotencyKey, request);
        if (queue.find(job.id()).isEmpty()) {
            BuildJobSpec spec = new BuildJobSpec(ownerId, request.boardFqbn(), request.sourceRef(), job.correlationId());
            queue.enqueue(job.id(), "build", spec.encode(), DEFAULT_MAX_ATTEMPTS, now);
        }
        return job.id();
    }

    /** Claims and runs the next queued build with lease heartbeats and cancellation guards. */
    public Optional<BuildJob> processNext(Instant now) {
        Optional<Job> claimed = queue.claim(workerId, now, DEFAULT_LEASE);
        if (claimed.isEmpty()) {
            return Optional.empty();
        }
        Job q = claimed.get();
        BuildJobSpec spec = BuildJobSpec.parse(q.payload());
        String previousCid = MDC.get(CorrelationIds.MDC_KEY);
        if (spec.correlationId() != null) {
            MDC.put(CorrelationIds.MDC_KEY, spec.correlationId());
        }

        BuildJob existing = builds.get(spec.ownerId(), q.id());
        if (existing.status() == BuildStatus.CANCELLED) {
            queue.cancel(q.id(), Instant.now());
            return Optional.of(existing);
        }
        if (existing.status() != BuildStatus.QUEUED) {
            // Legacy/terminal build still lingering in job_queue: retire permanently to prevent zombie requeue loops.
            queue.failTerminal(q.id(), workerId, "build already in terminal state " + existing.status(), Instant.now());
            return Optional.of(existing);
        }

        EphemeralWorkspace ephemeral = null;
        ScheduledExecutorService hbPool = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "microide-lease-hb");
            t.setDaemon(true);
            return t;
        });
        ScheduledFuture<?> heartbeat = hbPool.scheduleAtFixedRate(
                () -> queue.heartbeat(q.id(), workerId, Instant.now(), DEFAULT_LEASE),
                30, 30, TimeUnit.SECONDS);

        try {
            builds.start(q.id());
            Consumer<String> logSink = line -> builds.appendLog(q.id(), "INFO", line);
            MaterializedSource materialized = materializeSource(spec, logSink);
            ephemeral = materialized.workspace();
            String effectiveSourceRef = materialized.sourcePath();
            List<String> resolvedLibs = resolveLockedLibraries(existing.lockedDependencies(), logSink);

            if (builds.isCancelled(q.id())) {
                queue.cancel(q.id(), Instant.now());
                return Optional.of(builds.get(spec.ownerId(), q.id()));
            }

            Compiler.CompileOutcome outcome = compiler.compile(
                    new Compiler.CompileRequest(resolveCompileFqbn(spec.boardFqbn()), effectiveSourceRef, resolvedLibs),
                    logSink,
                    () -> builds.isCancelled(q.id()));

            if (builds.isCancelled(q.id())) {
                queue.cancel(q.id(), Instant.now());
                return Optional.of(builds.get(spec.ownerId(), q.id()));
            }

            if (outcome.success()) {
                BuildJob done = builds.succeed(q.id(), outcome.firmware());
                storeMetadata(spec, q.id(), outcome.firmware(), now);
                queue.complete(q.id(), workerId, Instant.now());
                return Optional.of(done);
            }
            // Deterministic compile error: terminal failure (do NOT requeue an already-FAILED build!).
            BuildJob failed = builds.fail(q.id(), outcome.message());
            queue.failTerminal(q.id(), workerId, outcome.message(), Instant.now());
            return Optional.of(failed);
        } catch (SourceNotFoundException | InvalidSourceArchiveException e) {
            // Deterministic source error: terminal failure, no retry.
            builds.appendLog(q.id(), "ERROR", e.getMessage());
            BuildJob failed = builds.fail(q.id(), e.getMessage());
            queue.failTerminal(q.id(), workerId, e.getMessage(), Instant.now());
            return Optional.of(failed);
        } catch (IOException e) {
            String msg = "failed to prepare build workspace: " + e.getMessage();
            builds.appendLog(q.id(), "ERROR", msg);
            BuildJob failed = builds.fail(q.id(), msg);
            queue.failTerminal(q.id(), workerId, msg, Instant.now());
            return Optional.of(failed);
        } finally {
            heartbeat.cancel(true);
            hbPool.shutdownNow();
            if (ephemeral != null) {
                ephemeral.close();
            }
            if (previousCid == null) {
                MDC.remove(CorrelationIds.MDC_KEY);
            } else {
                MDC.put(CorrelationIds.MDC_KEY, previousCid);
            }
        }
    }

    private record MaterializedSource(String sourcePath, EphemeralWorkspace workspace) {
    }

    private static final class SourceNotFoundException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        SourceNotFoundException(String message) {
            super(message);
        }
    }

    private static final class InvalidSourceArchiveException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        InvalidSourceArchiveException(String message) {
            super(message);
        }
    }

    /**
     * Loads the user's immutable source snapshot strictly from owner-scoped {@link ObjectStorage}.
     * Never resolves client-supplied {@code sourceRef} as a local filesystem path and never falls back to a starter sketch.
     */
    private MaterializedSource materializeSource(BuildJobSpec spec, Consumer<String> onLog) throws IOException {
        String ref = spec.sourceRef();
        if (!storage.exists(spec.ownerId(), ref)) {
            throw new SourceNotFoundException("SOURCE_NOT_FOUND: source snapshot '" + ref + "' does not exist");
        }

        EphemeralWorkspace ws = EphemeralWorkspace.create();
        Path sketchDir = ws.root().resolve("sketch");
        Files.createDirectories(sketchDir);
        try {
            byte[] bytes = storage.get(spec.ownerId(), ref);
            if (isZip(bytes)) {
                extractZipSketch(bytes, sketchDir);
                onLog.accept("[source] Extracted project snapshot from S3: " + ref);
            } else {
                if (bytes.length > MAX_ZIP_ENTRY_BYTES) {
                    throw new InvalidSourceArchiveException("SOURCE_TOO_LARGE: sketch exceeds 2 MiB limit");
                }
                Files.write(sketchDir.resolve("sketch.ino"), bytes);
                onLog.accept("[source] Loaded sketch source from S3: " + ref);
            }
            return new MaterializedSource(sketchDir.toString(), ws);
        } catch (IOException | RuntimeException e) {
            ws.close();
            throw e;
        }
    }

    private static boolean isZip(byte[] bytes) {
        return bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 3 && bytes[3] == 4;
    }

    /**
     * Hardened ZIP extractor (P1-08): preserves relative directory tree, strips optional leading {@code src/}
     * prefix so headers and sketch live together for {@code arduino-cli}, rejects traversal / duplicates / oversized archives.
     */
    static void extractZipSketch(byte[] zipBytes, Path sketchDir) throws IOException {
        Path normalizedRoot = sketchDir.toAbsolutePath().normalize();
        Set<String> seenPaths = new HashSet<>();
        boolean hasSketchIno = false;
        Path firstIno = null;
        int entries = 0;
        long totalBytes = 0;

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                entries++;
                if (entries > MAX_ZIP_ENTRIES) {
                    throw new InvalidSourceArchiveException("INVALID_ARCHIVE: exceeds maximum of " + MAX_ZIP_ENTRIES + " files");
                }
                String rawName = entry.getName();
                if (rawName == null || rawName.isBlank() || rawName.contains("\\") || rawName.startsWith("/")) {
                    throw new InvalidSourceArchiveException("INVALID_ARCHIVE: unsafe entry path '" + rawName + "'");
                }
                String normalized = normalizeRelativeEntry(rawName);
                if (normalized == null) {
                    throw new InvalidSourceArchiveException("INVALID_ARCHIVE: path traversal or excessive depth in '" + rawName + "'");
                }
                if (!seenPaths.add(normalized.toLowerCase(Locale.ROOT))) {
                    throw new InvalidSourceArchiveException("INVALID_ARCHIVE: duplicate path '" + normalized + "'");
                }
                if (!isSupportedSourceFile(normalized)) {
                    continue;
                }

                byte[] content = readBounded(zis, MAX_ZIP_ENTRY_BYTES, normalized);
                totalBytes += content.length;
                if (totalBytes > MAX_ZIP_TOTAL_BYTES) {
                    throw new InvalidSourceArchiveException("INVALID_ARCHIVE: total uncompressed size exceeds 10 MiB");
                }

                Path target = normalizedRoot.resolve(normalized).normalize();
                if (!target.startsWith(normalizedRoot)) {
                    throw new InvalidSourceArchiveException("INVALID_ARCHIVE: entry escapes workspace root");
                }
                Files.createDirectories(target.getParent());
                Files.write(target, content);

                if (normalized.equals("sketch.ino")) {
                    hasSketchIno = true;
                } else if (firstIno == null && normalized.toLowerCase(Locale.ROOT).endsWith(".ino")) {
                    firstIno = target;
                }
            }
        }
        if (!hasSketchIno) {
            if (firstIno != null) {
                Files.move(firstIno, normalizedRoot.resolve("sketch.ino"));
            } else {
                throw new InvalidSourceArchiveException("INVALID_ARCHIVE: archive does not contain an .ino sketch file");
            }
        }
    }

    private static String normalizeRelativeEntry(String rawName) {
        String cleaned = rawName.replaceAll("^\\./+", "");
        if (cleaned.startsWith("src/")) {
            cleaned = cleaned.substring("src/".length());
        }
        if (cleaned.isBlank()) {
            return null;
        }
        String[] segments = cleaned.split("/");
        if (segments.length > MAX_ZIP_DEPTH) {
            return null;
        }
        for (String seg : segments) {
            if (seg.isEmpty() || seg.equals(".") || seg.equals("..") || seg.indexOf('\0') >= 0) {
                return null;
            }
        }
        return String.join("/", segments);
    }

    private static boolean isSupportedSourceFile(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".ino") || lower.endsWith(".h") || lower.endsWith(".hpp")
                || lower.endsWith(".cpp") || lower.endsWith(".c");
    }

    private static byte[] readBounded(ZipInputStream zis, int maxBytes, String entryName) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0;
        int n;
        while ((n = zis.read(buf)) >= 0) {
            total += n;
            if (total > maxBytes) {
                throw new InvalidSourceArchiveException("INVALID_ARCHIVE: entry '" + entryName + "' exceeds 2 MiB limit");
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** Maps alias/CH340G board IDs to the exact FQBN accepted by arduino-cli. */
    static String resolveCompileFqbn(String fqbn) {
        if (fqbn == null) {
            return "arduino:avr:uno";
        }
        return switch (fqbn) {
            case "arduino:avr:unoch340g" -> "arduino:avr:uno";
            case "arduino:avr:nano_ch340g" -> "arduino:avr:nano";
            case "arduino:avr:mega_ch340g" -> "arduino:avr:mega";
            case "arduino:avr:pro3v3" -> "arduino:avr:pro:cpu=8MHzatmega328";
            default -> fqbn;
        };
    }

    /**
     * Resolves pinned {@code lockedDependencies} against the immutable pre-installed library store
     * ({@code MICROIDE_LOCKED_LIBS_DIR}, default {@code /home/microide/locked-libs}) so builds link
     * ONLY the exact declared library versions (P1-07).
     */
    static List<String> resolveLockedLibraries(
            List<CreateBuildRequest.LockedDependency> deps,
            Consumer<String> logSink) {
        if (deps == null || deps.isEmpty()) {
            return List.of();
        }
        String dirEnv = System.getenv("MICROIDE_LOCKED_LIBS_DIR");
        Path storeRoot = Path.of((dirEnv == null || dirEnv.isBlank()) ? "/home/microide/locked-libs" : dirEnv)
                .toAbsolutePath().normalize();
        if (!Files.isDirectory(storeRoot)) {
            return List.of();
        }
        List<String> resolved = new ArrayList<>();
        for (CreateBuildRequest.LockedDependency dep : deps) {
            if (dep == null || dep.libraryId() == null || dep.version() == null) {
                continue;
            }
            String cleanId = dep.libraryId().trim().toLowerCase(Locale.ROOT);
            String cleanVer = dep.version().trim();
            if (!cleanId.matches("[a-z0-9._-]+") || !cleanVer.matches("[0-9A-Za-z._-]+")) {
                throw new InvalidSourceArchiveException("INVALID_DEPENDENCY: unsafe library coordinate " + dep.libraryId());
            }
            Path candidate = storeRoot.resolve(cleanId + "@" + cleanVer).normalize();
            if (!candidate.startsWith(storeRoot) || !Files.isDirectory(candidate)) {
                throw new InvalidSourceArchiveException(
                        "LOCKED_LIBRARY_UNAVAILABLE: " + cleanId + "@" + cleanVer + " is not in the pinned worker library store");
            }
            resolved.add(candidate.toString());
            logSink.accept("[libs] Linked pinned library " + cleanId + "@" + cleanVer);
        }
        return List.copyOf(resolved);
    }

    static String metadataKey(String buildId) {
        return "builds/" + buildId + "/metadata.json";
    }

    private void storeMetadata(BuildJobSpec spec, String buildId, byte[] firmware, Instant now) {
        String format = spec.boardFqbn() != null && spec.boardFqbn().startsWith("arduino:avr:")
                ? "intel-hex"
                : "raw-bin";
        ToolchainInfo tc = (compiler instanceof ToolchainProbe probe)
                ? probe.detectToolchain(resolveCompileFqbn(spec.boardFqbn()))
                : ToolchainInfo.unknown();
        String sha = Checksums.sha256Hex(firmware);
        String json = "{\"buildId\":\"" + buildId + "\",\"boardFqbn\":\"" + spec.boardFqbn()
                + "\",\"sourceRef\":\"" + spec.sourceRef() + "\",\"format\":\"" + format
                + "\",\"coreId\":\"" + tc.coreId() + "\",\"coreVersion\":\"" + tc.coreVersion()
                + "\",\"cliVersion\":\"" + tc.cliVersion() + "\",\"firmwareSha256\":\"" + sha
                + "\",\"sizeBytes\":" + firmware.length
                + ",\"workerId\":\"" + workerId + "\",\"builtAt\":\"" + now + "\"}";
        storage.put(spec.ownerId(), metadataKey(buildId),
                json.getBytes(StandardCharsets.UTF_8), null, METADATA_RETENTION);
    }
}
