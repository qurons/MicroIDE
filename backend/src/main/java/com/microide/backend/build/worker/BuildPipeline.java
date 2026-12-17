package com.microide.backend.build.worker;

import com.microide.backend.build.BuildJob;
import com.microide.backend.build.BuildService;
import com.microide.backend.build.CreateBuildRequest;
import com.microide.backend.build.worker.isolation.EphemeralWorkspace;
import com.microide.backend.queue.Job;
import com.microide.backend.queue.JobQueue;
import com.microide.backend.shared.web.CorrelationIds;
import com.microide.backend.storage.Checksums;
import com.microide.backend.storage.ObjectStorage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.slf4j.MDC;

/**
 * End-to-end build pipeline (MI-116/MI-117) wiring the layers: submit creates a build via {@link BuildService}
 * (MI-114 service, MI-110 state machine) and enqueues a job on the {@link JobQueue} (MI-113); {@link #processNext}
 * claims it, runs the {@link Compiler} (MI-111), streams diagnostics, and on success stores both the firmware
 * artifact and a {@link BuildMetadata} document (core/cli versions, MI-117) via {@link ObjectStorage} (MI-104).
 * In production {@link #processNext} runs inside the isolated build-worker container (MI-112).
 */
public class BuildPipeline {

    private static final Duration LEASE = Duration.ofMinutes(5);
    private static final Duration ARTIFACT_RETENTION = Duration.ofDays(30);
    private static final int MAX_ATTEMPTS = 3;

    private final BuildService builds;
    private final JobQueue queue;
    private final Compiler compiler;
    private final ObjectStorage storage;
    private final String workerId;

    public BuildPipeline(BuildService builds, JobQueue queue, Compiler compiler, ObjectStorage storage, String workerId) {
        this.builds = builds;
        this.queue = queue;
        this.compiler = compiler;
        this.storage = storage;
        this.workerId = workerId;
    }

    public String submit(String ownerId, CreateBuildRequest request, String idempotencyKey, Instant now) {
        BuildJob job = builds.create(ownerId, idempotencyKey, request);
        BuildJobSpec spec = new BuildJobSpec(ownerId, request.boardFqbn(), request.sourceRef(), job.correlationId());
        queue.enqueue(job.id(), "build", spec.encode(), MAX_ATTEMPTS, now);
        return job.id();
    }

    public Optional<BuildJob> processNext(Instant now) {
        Optional<Job> claimed = queue.claim(workerId, now, LEASE);
        if (claimed.isEmpty()) {
            return Optional.empty();
        }
        Job q = claimed.get();
        BuildJobSpec spec = BuildJobSpec.parse(q.payload());

        String previousCid = MDC.get(CorrelationIds.MDC_KEY);
        if (spec.correlationId() != null) {
            MDC.put(CorrelationIds.MDC_KEY, spec.correlationId());
        }
        EphemeralWorkspace ephemeral = null;
        try {
            builds.start(q.id());
            Consumer<String> logSink = line -> builds.appendLog(q.id(), "INFO", line);
            String effectiveSourceRef = spec.sourceRef();
            if (compiler instanceof ArduinoCliCompiler) {
                MaterializedSource materialized = materializeSource(spec, logSink);
                ephemeral = materialized.workspace();
                effectiveSourceRef = materialized.sourcePath();
            }
            Compiler.CompileOutcome outcome = compiler.compile(
                    new Compiler.CompileRequest(resolveCompileFqbn(spec.boardFqbn()), effectiveSourceRef),
                    logSink);

            if (outcome.success()) {
                BuildJob done = builds.succeed(q.id(), outcome.firmware());
                storeMetadata(spec, q.id(), outcome.firmware(), now);
                queue.complete(q.id(), workerId, now);
                return Optional.of(done);
            }
            BuildJob failed = builds.fail(q.id(), outcome.message());
            queue.fail(q.id(), workerId, outcome.message(), now);
            return Optional.of(failed);
        } catch (IOException e) {
            String msg = "failed to prepare build workspace: " + e.getMessage();
            BuildJob failed = builds.fail(q.id(), msg);
            queue.fail(q.id(), workerId, msg, now);
            return Optional.of(failed);
        } finally {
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

    private MaterializedSource materializeSource(BuildJobSpec spec, Consumer<String> onLog) throws IOException {
        String ref = spec.sourceRef();
        try {
            Path existing = Path.of(ref);
            if (Files.exists(existing)) {
                return new MaterializedSource(ref, null);
            }
            if (existing.isAbsolute()) {
                return new MaterializedSource(ref, null);
            }
        } catch (InvalidPathException ignored) {
            // Non-path source references (e.g. object keys) are resolved via ObjectStorage below.
        }

        EphemeralWorkspace ws = EphemeralWorkspace.create();
        Path sketchDir = ws.root().resolve("sketch");
        Files.createDirectories(sketchDir);
        try {
            if (storage.exists(spec.ownerId(), ref)) {
                byte[] bytes = storage.get(spec.ownerId(), ref);
                if (isZip(bytes)) {
                    extractZipSketch(bytes, sketchDir);
                    onLog.accept("[source] Extracted project archive from S3: " + ref);
                } else {
                    Files.write(sketchDir.resolve("sketch.ino"), bytes);
                    onLog.accept("[source] Loaded sketch source from S3: " + ref);
                }
            } else {
                Files.writeString(sketchDir.resolve("sketch.ino"), defaultStarterSketch(spec.boardFqbn()));
                onLog.accept("[source] Materialized starter sketch for '" + ref + "'");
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

    private static void extractZipSketch(byte[] zipBytes, Path sketchDir) throws IOException {
        Path normalizedRoot = sketchDir.toAbsolutePath().normalize();
        boolean hasMainIno = false;
        Path firstIno = null;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            int count = 0;
            while ((entry = zis.getNextEntry()) != null) {
                if (++count > 200) {
                    throw new IOException("archive exceeds 200 entries");
                }
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName().replace('\\', '/');
                if (name.startsWith("/") || name.contains("..")) {
                    throw new IOException("unsafe archive entry path: " + name);
                }
                String baseName = Path.of(name).getFileName().toString();
                if (!(baseName.endsWith(".ino") || baseName.endsWith(".cpp") || baseName.endsWith(".c")
                        || baseName.endsWith(".h") || baseName.endsWith(".hpp"))) {
                    continue;
                }
                Path dest = normalizedRoot.resolve(baseName).normalize();
                if (!dest.startsWith(normalizedRoot)) {
                    throw new IOException("unsafe destination path: " + name);
                }
                Files.write(dest, zis.readNBytes(2 * 1024 * 1024));
                if ("sketch.ino".equals(baseName)) {
                    hasMainIno = true;
                } else if (baseName.endsWith(".ino") && firstIno == null) {
                    firstIno = dest;
                }
            }
        }
        if (!hasMainIno && firstIno != null) {
            Files.move(firstIno, normalizedRoot.resolve("sketch.ino"));
        }
    }

    private static String defaultStarterSketch(String boardFqbn) {
        int ledPin = (boardFqbn != null && boardFqbn.startsWith("esp32:")) ? 2 : 13;
        return "// MicroIDE Cloud Build Starter Sketch (" + boardFqbn + ")\n"
                + "#include <Arduino.h>\n\n"
                + "constexpr int kLedPin = " + ledPin + ";\n\n"
                + "void setup() {\n"
                + "  pinMode(kLedPin, OUTPUT);\n"
                + "}\n\n"
                + "void loop() {\n"
                + "  digitalWrite(kLedPin, HIGH);\n"
                + "  delay(500);\n"
                + "  digitalWrite(kLedPin, LOW);\n"
                + "  delay(500);\n"
                + "}\n";
    }

    private void storeMetadata(BuildJobSpec spec, String buildId, byte[] firmware, Instant now) {
        ToolchainInfo toolchain = (compiler instanceof ToolchainProbe probe)
                ? probe.detectToolchain(spec.boardFqbn())
                : ToolchainInfo.unknown();
        BuildMetadata metadata = new BuildMetadata(buildId, spec.boardFqbn(), Checksums.sha256Hex(firmware), toolchain, now);
        storage.put(spec.ownerId(), metadataKey(buildId), metadata.toJson().getBytes(StandardCharsets.UTF_8), null, ARTIFACT_RETENTION);
    }

    public static String resolveCompileFqbn(String boardFqbn) {
        if (boardFqbn == null) {
            return "";
        }
        return switch (boardFqbn) {
            case "arduino:avr:unoch340g" -> "arduino:avr:uno";
            case "arduino:avr:nano_ch340g" -> "arduino:avr:nano";
            case "arduino:avr:mega_ch340g" -> "arduino:avr:mega";
            case "arduino:avr:pro3v3" -> "arduino:avr:pro:cpu=8MHzatmega328";
            default -> boardFqbn;
        };
    }

    public static String metadataKey(String buildId) {
        return "builds/" + buildId + "/metadata.json";
    }
}
