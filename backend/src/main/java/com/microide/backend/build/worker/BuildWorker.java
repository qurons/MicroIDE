package com.microide.backend.build.worker;

import com.microide.backend.build.domain.Build;
import com.microide.backend.build.domain.BuildEvent;
import com.microide.backend.queue.Job;
import com.microide.backend.queue.JobQueue;
import com.microide.backend.shared.web.CorrelationIds;
import com.microide.backend.storage.ObjectStorage;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.MDC;

/**
 * Build worker (MI-111): claims a job from the {@link JobQueue}, drives the {@link Build} state machine
 * (START → SUCCEED/FAIL) through a {@link Compiler}, streams logs, stores the firmware artifact via
 * {@link ObjectStorage}, and completes or fails the queue job (which handles retry / dead-letter). Production
 * runs {@link #processOnce} in a loop; the container image + arduino-cli pin live in the build-worker module
 * (docs/notes/MI-111-worker.md).
 */
public class BuildWorker {

    private static final Duration ARTIFACT_RETENTION = Duration.ofDays(30);

    private final JobQueue queue;
    private final Compiler compiler;
    private final ObjectStorage storage;
    private final String workerId;

    public BuildWorker(JobQueue queue, Compiler compiler, ObjectStorage storage, String workerId) {
        this.queue = queue;
        this.compiler = compiler;
        this.storage = storage;
        this.workerId = workerId;
    }

    public Optional<WorkerOutcome> processOnce(Instant now, Duration lease) {
        Optional<Job> claimed = queue.claim(workerId, now, lease);
        if (claimed.isEmpty()) {
            return Optional.empty();
        }
        Job job = claimed.get();

        BuildJobSpec spec;
        try {
            spec = BuildJobSpec.parse(job.payload());
        } catch (IllegalArgumentException badPayload) {
            queue.fail(job.id(), workerId, "invalid job payload: " + badPayload.getMessage(), now);
            return Optional.of(new WorkerOutcome(job.id(), null, List.of(), "invalid job payload", false));
        }

        String previousCid = MDC.get(CorrelationIds.MDC_KEY);
        if (spec.correlationId() != null) {
            MDC.put(CorrelationIds.MDC_KEY, spec.correlationId());
        }
        try {
            queue.heartbeat(job.id(), workerId, now, lease);
            Build build = Build.create(job.id(), job.maxAttempts(), now).apply(BuildEvent.START, now);

            List<String> logs = new ArrayList<>();
            Compiler.CompileOutcome outcome = compiler.compile(
                    new Compiler.CompileRequest(spec.boardFqbn(), spec.sourceRef()), logs::add);

            if (outcome.success()) {
                build = build.apply(BuildEvent.SUCCEED, now);
                storage.put(spec.ownerId(), artifactKey(job.id()), outcome.firmware(), null, ARTIFACT_RETENTION);
                queue.complete(job.id(), workerId, now);
                return Optional.of(new WorkerOutcome(job.id(), build.status(), List.copyOf(logs), outcome.message(), true));
            }

            build = build.apply(BuildEvent.FAIL, now);
            queue.fail(job.id(), workerId, outcome.message(), now);
            return Optional.of(new WorkerOutcome(job.id(), build.status(), List.copyOf(logs), outcome.message(), false));
        } finally {
            if (previousCid == null) {
                MDC.remove(CorrelationIds.MDC_KEY);
            } else {
                MDC.put(CorrelationIds.MDC_KEY, previousCid);
            }
        }
    }

    public static String artifactKey(String buildId) {
        return "builds/" + buildId + "/firmware.bin";
    }
}
