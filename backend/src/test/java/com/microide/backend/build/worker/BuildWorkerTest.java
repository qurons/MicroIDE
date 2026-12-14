package com.microide.backend.build.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microide.backend.build.BuildStatus;
import com.microide.backend.queue.InMemoryJobQueue;
import com.microide.backend.queue.JobState;
import com.microide.backend.storage.InMemoryObjectStorage;
import java.time.Duration;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class BuildWorkerTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");
    private static final Duration LEASE = Duration.ofSeconds(60);

    @Test
    void successfulBuildStoresArtifactAndCompletesJob() {
        InMemoryJobQueue queue = new InMemoryJobQueue();
        InMemoryObjectStorage storage = new InMemoryObjectStorage();
        queue.enqueue("b1", "build", "alice|esp32:esp32:esp32s3|proj/main.ino", 3, T0);
        BuildWorker worker = new BuildWorker(queue,
                new FakeCompiler(true, "firmware".getBytes(StandardCharsets.UTF_8), "ok"), storage, "w1");

        WorkerOutcome outcome = worker.processOnce(T0, LEASE).orElseThrow();

        assertEquals(BuildStatus.SUCCEEDED, outcome.status());
        assertTrue(outcome.artifactStored());
        assertFalse(outcome.logs().isEmpty());
        assertEquals(JobState.SUCCEEDED, queue.find("b1").orElseThrow().state());
        assertTrue(storage.exists("alice", "builds/b1/firmware.bin"));
    }

    @Test
    void failedBuildFailsBuildAndRequeuesJobForRetry() {
        InMemoryJobQueue queue = new InMemoryJobQueue();
        InMemoryObjectStorage storage = new InMemoryObjectStorage();
        queue.enqueue("b2", "build", "bob|arduino:avr:uno|src/sk.ino", 3, T0);
        BuildWorker worker = new BuildWorker(queue,
                new FakeCompiler(false, new byte[0], "compile error"), storage, "w1");

        WorkerOutcome outcome = worker.processOnce(T0, LEASE).orElseThrow();

        assertEquals(BuildStatus.FAILED, outcome.status());
        assertFalse(outcome.artifactStored());
        // queue requeued the job (attempts 1 < 3) for retry
        assertEquals(JobState.QUEUED, queue.find("b2").orElseThrow().state());
        assertEquals(1, queue.find("b2").orElseThrow().attempts());
    }

    @Test
    void invalidPayloadFailsJobWithoutRunningCompiler() {
        InMemoryJobQueue queue = new InMemoryJobQueue();
        InMemoryObjectStorage storage = new InMemoryObjectStorage();
        queue.enqueue("b3", "build", "not-a-valid-payload", 3, T0);
        BuildWorker worker = new BuildWorker(queue, new FakeCompiler(true, new byte[]{1}, "ok"), storage, "w1");

        WorkerOutcome outcome = worker.processOnce(T0, LEASE).orElseThrow();

        assertNull(outcome.status()); // rejected before a build started
        assertEquals(JobState.QUEUED, queue.find("b3").orElseThrow().state()); // failed → requeued
    }

    @Test
    void emptyQueueYieldsNothing() {
        BuildWorker worker = new BuildWorker(new InMemoryJobQueue(),
                new FakeCompiler(true, new byte[]{1}, "ok"), new InMemoryObjectStorage(), "w1");
        assertTrue(worker.processOnce(T0, LEASE).isEmpty());
    }
}
