package com.microide.backend.shared.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microide.backend.build.BuildJob;
import com.microide.backend.build.BuildService;
import com.microide.backend.build.CreateBuildRequest;
import com.microide.backend.build.InMemoryBuildRepository;
import com.microide.backend.build.worker.BuildPipeline;
import com.microide.backend.build.worker.Compiler;
import com.microide.backend.queue.InMemoryJobQueue;
import com.microide.backend.shared.web.CorrelationIds;
import com.microide.backend.storage.InMemoryObjectStorage;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

/**
 * MI-153 observability tests: verifies end-to-end correlationId propagation from API request MDC through
 * BuildService + JobQueue into worker compilation MDC, plus Micrometer build duration, counters, and
 * queue-depth gauge.
 */
class ObservabilityTest {

    @Test
    void correlationIdPropagatesFromApiToWorkerAndMetricsRecordQueueAndDuration() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        BuildMetrics metrics = new BuildMetrics(registry);
        InMemoryJobQueue queue = new InMemoryJobQueue();
        metrics.bindQueueDepth(queue::queuedCount);

        InMemoryObjectStorage storage = new InMemoryObjectStorage();
        storage.put("alice", "src/main.ino", "void setup(){}\nvoid loop(){}\n".getBytes(StandardCharsets.UTF_8), null, java.time.Duration.ofHours(1));
        BuildService service = new BuildService(new InMemoryBuildRepository(), storage, metrics);
        AtomicReference<String> seenInCompiler = new AtomicReference<>();
        Compiler capturingCompiler = (req, logSink) -> {
            seenInCompiler.set(MDC.get(CorrelationIds.MDC_KEY));
            logSink.accept("compiled " + req.boardFqbn());
            return Compiler.CompileOutcome.ok("bin".getBytes(StandardCharsets.UTF_8));
        };
        BuildPipeline pipeline = new BuildPipeline(service, queue, capturingCompiler, storage, "w-obs");

        Instant now = Instant.parse("2026-12-14T12:00:00Z");
        String cid = "0123456789abcdef0123456789abcdef";
        MDC.put(CorrelationIds.MDC_KEY, cid);
        String buildId;
        try {
            CreateBuildRequest req = new CreateBuildRequest(
                    "esp32:esp32:esp32s3",
                    "src/main.ino",
                    List.of(new CreateBuildRequest.LockedDependency("arduinojson", "7.2.0", "sha-abc")));
            buildId = pipeline.submit("alice", req, "idem-obs", now);
        } finally {
            MDC.remove(CorrelationIds.MDC_KEY);
        }

        // Queue depth reflects the pending job before worker claims it
        assertEquals(1.0, registry.get(BuildMetrics.QUEUE_DEPTH).gauge().value());

        // Worker runs outside the HTTP thread (MDC is empty) yet restores correlationId from the queued spec
        assertNull(MDC.get(CorrelationIds.MDC_KEY));
        BuildJob finished = pipeline.processNext(now.plusSeconds(1)).orElseThrow();
        assertNull(MDC.get(CorrelationIds.MDC_KEY)); // cleaned up after worker finishes

        assertEquals(cid, seenInCompiler.get());
        assertEquals(cid, finished.correlationId());
        assertEquals(1, finished.lockedDependencies().size());
        assertEquals("arduinojson", finished.lockedDependencies().getFirst().libraryId());

        // Metrics recorded created, completed(succeeded), duration timer, and queue drained to 0
        assertEquals(1.0, registry.get(BuildMetrics.BUILDS_CREATED).counter().count());
        assertEquals(1.0, registry.get(BuildMetrics.BUILDS_COMPLETED).tag("outcome", "succeeded").counter().count());
        assertTrue(registry.get(BuildMetrics.BUILD_DURATION).timer().count() >= 1);
        assertEquals(0.0, registry.get(BuildMetrics.QUEUE_DEPTH).gauge().value());
        assertNotNull(service.get("alice", buildId).correlationId());
    }
}
