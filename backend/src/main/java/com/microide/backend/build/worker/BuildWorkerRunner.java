package com.microide.backend.build.worker;

import com.microide.backend.build.BuildService;
import com.microide.backend.queue.JobQueue;
import com.microide.backend.storage.ObjectStorage;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Opt-in background build worker poller ({@code microide.worker.enabled=true}, MI-111 / MI-113):
 * polls {@link JobQueue} on a dedicated daemon thread, claims queued builds, executes compilation via
 * {@link BuildPipeline}, streams logs into {@link BuildService}, and stores artifacts in {@link ObjectStorage}.
 */
@Component
@ConditionalOnProperty(name = "microide.worker.enabled", havingValue = "true")
public class BuildWorkerRunner {

    private static final Logger log = LoggerFactory.getLogger(BuildWorkerRunner.class);

    private final BuildPipeline pipeline;
    private final JobQueue queue;
    private final long pollIntervalMs;
    private final ScheduledExecutorService executor;
    private final ScheduledExecutorService reaperExecutor;

    public BuildWorkerRunner(
            BuildService builds,
            JobQueue queue,
            ObjectStorage storage,
            @Value("${microide.worker.id:worker-local-1}") String workerId,
            @Value("${microide.worker.compiler:arduino-cli}") String compilerMode,
            @Value("${microide.worker.poll-interval-ms:500}") long pollIntervalMs) {
        Compiler compiler = "local-sim".equalsIgnoreCase(compilerMode)
                ? new LocalSimCompiler()
                : new ArduinoCliCompiler();
        this.pipeline = new BuildPipeline(builds, queue, compiler, storage, workerId);
        this.queue = queue;
        this.pollIntervalMs = pollIntervalMs;
        this.executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "microide-build-worker");
            t.setDaemon(true);
            return t;
        });
        this.reaperExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "microide-lease-reaper");
            t.setDaemon(true);
            return t;
        });
    }

    @PostConstruct
    void start() {
        executor.scheduleWithFixedDelay(this::pollOnce, pollIntervalMs, pollIntervalMs, TimeUnit.MILLISECONDS);
        reaperExecutor.scheduleWithFixedDelay(this::reapExpiredOnce, 30, 30, TimeUnit.SECONDS);
        log.info("MicroIDE BuildWorkerRunner started (poll={}ms, leaseReaper=30s)", pollIntervalMs);
    }

    void pollOnce() {
        try {
            pipeline.processNext(Instant.now());
        } catch (Exception e) {
            log.warn("Worker poll error: {}", e.getMessage());
        }
    }

    void reapExpiredOnce() {
        try {
            int reaped = queue.reapExpiredLeases(Instant.now());
            if (reaped > 0) {
                log.warn("Reaped {} expired build job lease(s)", reaped);
            }
        } catch (Exception e) {
            log.warn("Lease reaper error: {}", e.getMessage());
        }
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
        reaperExecutor.shutdownNow();
    }

    /** Deterministic local-dev simulator when arduino-cli is not installed on the developer host. */
    private static final class LocalSimCompiler implements Compiler {
        @Override
        public CompileOutcome compile(CompileRequest request, Consumer<String> onLog) {
            onLog.accept("[sandbox] worker policy: --network=none --read-only --cap-drop=ALL");
            onLog.accept("[compile] Target board: " + request.boardFqbn());
            onLog.accept("[compile] Source ref: " + request.sourceRef());
            onLog.accept("[link] Packaging deterministic local-sim firmware image...");
            byte[] firmware = ("MICROIDE-SIM-BIN:" + request.boardFqbn() + ":" + request.sourceRef())
                    .getBytes(StandardCharsets.UTF_8);
            onLog.accept("[done] Firmware packaged (" + firmware.length + " bytes)");
            return CompileOutcome.ok(firmware);
        }
    }
}
