package com.microide.backend.build.worker;

import com.microide.backend.build.BuildJob;
import com.microide.backend.build.BuildService;
import com.microide.backend.build.CreateBuildRequest;
import com.microide.backend.queue.Job;
import com.microide.backend.queue.JobQueue;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * End-to-end build pipeline (MI-116) wiring the layers together: a submit creates a build via {@link BuildService}
 * (MI-114 API service, MI-110 status state machine) and enqueues a job on the {@link JobQueue} (MI-113);
 * {@link #processNext} claims it, runs the {@link Compiler} (MI-111) and records the result — success stores the
 * firmware artifact via {@link com.microide.backend.storage.ObjectStorage} (MI-104), failure captures
 * diagnostics and lets the queue retry / dead-letter. In production {@link #processNext} runs inside the
 * isolated build-worker container (MI-112).
 */
public class BuildPipeline {

    private static final Duration LEASE = Duration.ofMinutes(5);
    private static final int MAX_ATTEMPTS = 3;

    private final BuildService builds;
    private final JobQueue queue;
    private final Compiler compiler;
    private final String workerId;

    public BuildPipeline(BuildService builds, JobQueue queue, Compiler compiler, String workerId) {
        this.builds = builds;
        this.queue = queue;
        this.compiler = compiler;
        this.workerId = workerId;
    }

    public String submit(String ownerId, CreateBuildRequest request, String idempotencyKey, Instant now) {
        BuildJob job = builds.create(ownerId, idempotencyKey, request);
        queue.enqueue(job.id(), "build", ownerId + "|" + request.boardFqbn() + "|" + request.sourceRef(),
                MAX_ATTEMPTS, now);
        return job.id();
    }

    public Optional<BuildJob> processNext(Instant now) {
        Optional<Job> claimed = queue.claim(workerId, now, LEASE);
        if (claimed.isEmpty()) {
            return Optional.empty();
        }
        Job q = claimed.get();
        BuildJobSpec spec = BuildJobSpec.parse(q.payload());

        builds.start(q.id());
        Compiler.CompileOutcome outcome = compiler.compile(
                new Compiler.CompileRequest(spec.boardFqbn(), spec.sourceRef()),
                line -> builds.appendLog(q.id(), "INFO", line));

        if (outcome.success()) {
            BuildJob done = builds.succeed(q.id(), outcome.firmware());
            queue.complete(q.id(), workerId, now);
            return Optional.of(done);
        }
        BuildJob failed = builds.fail(q.id(), outcome.message());
        queue.fail(q.id(), workerId, outcome.message(), now);
        return Optional.of(failed);
    }
}
