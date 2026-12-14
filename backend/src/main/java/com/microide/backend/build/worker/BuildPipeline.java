package com.microide.backend.build.worker;

import com.microide.backend.build.BuildJob;
import com.microide.backend.build.BuildService;
import com.microide.backend.build.CreateBuildRequest;
import com.microide.backend.queue.Job;
import com.microide.backend.queue.JobQueue;
import com.microide.backend.shared.web.CorrelationIds;
import com.microide.backend.storage.Checksums;
import com.microide.backend.storage.ObjectStorage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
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
        try {
            builds.start(q.id());
            Compiler.CompileOutcome outcome = compiler.compile(
                    new Compiler.CompileRequest(spec.boardFqbn(), spec.sourceRef()),
                    line -> builds.appendLog(q.id(), "INFO", line));

            if (outcome.success()) {
                BuildJob done = builds.succeed(q.id(), outcome.firmware());
                storeMetadata(spec, q.id(), outcome.firmware(), now);
                queue.complete(q.id(), workerId, now);
                return Optional.of(done);
            }
            BuildJob failed = builds.fail(q.id(), outcome.message());
            queue.fail(q.id(), workerId, outcome.message(), now);
            return Optional.of(failed);
        } finally {
            if (previousCid == null) {
                MDC.remove(CorrelationIds.MDC_KEY);
            } else {
                MDC.put(CorrelationIds.MDC_KEY, previousCid);
            }
        }
    }

    private void storeMetadata(BuildJobSpec spec, String buildId, byte[] firmware, Instant now) {
        ToolchainInfo toolchain = (compiler instanceof ToolchainProbe probe)
                ? probe.detectToolchain(spec.boardFqbn())
                : ToolchainInfo.unknown();
        BuildMetadata metadata = new BuildMetadata(buildId, spec.boardFqbn(), Checksums.sha256Hex(firmware), toolchain, now);
        storage.put(spec.ownerId(), metadataKey(buildId), metadata.toJson().getBytes(StandardCharsets.UTF_8), null, ARTIFACT_RETENTION);
    }

    public static String metadataKey(String buildId) {
        return "builds/" + buildId + "/metadata.json";
    }
}
