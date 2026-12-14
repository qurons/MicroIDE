package com.microide.backend.build.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.microide.backend.build.BuildJob;
import com.microide.backend.build.BuildService;
import com.microide.backend.build.BuildStatus;
import com.microide.backend.build.CreateBuildRequest;
import com.microide.backend.build.InMemoryBuildRepository;
import com.microide.backend.build.api.ArtifactDto;
import com.microide.backend.build.worker.isolation.EphemeralWorkspace;
import com.microide.backend.queue.InMemoryJobQueue;
import com.microide.backend.queue.JobQueue;
import com.microide.backend.queue.JobState;
import com.microide.backend.storage.InMemoryObjectStorage;
import com.microide.backend.storage.ObjectStorage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/**
 * MI-116 end-to-end: submit → queue → worker → real {@code arduino-cli} compile → artifact + diagnostics,
 * across MI-110 (state machine) / MI-111 (compiler) / MI-113 (queue) / MI-114 (service) / MI-104 (storage) /
 * MI-112 (ephemeral workspace). Skips when arduino-cli or the AVR core is unavailable.
 */
class BuildPipelineTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    private static String arduinoCli() {
        for (String candidate : new String[] {"/opt/homebrew/bin/arduino-cli", "/usr/local/bin/arduino-cli", "arduino-cli"}) {
            if (candidate.equals("arduino-cli") || Files.exists(Path.of(candidate))) {
                return candidate;
            }
        }
        return null;
    }

    private boolean toolchainAvailable(String cli) {
        try {
            Process p = new ProcessBuilder(cli, "core", "list").redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void realUnoBuildProducesStoredArtifact() throws Exception {
        String cli = arduinoCli();
        assumeTrue(cli != null && toolchainAvailable(cli), "arduino-cli / AVR core not available");

        ObjectStorage storage = new InMemoryObjectStorage();
        BuildService builds = new BuildService(new InMemoryBuildRepository(), storage);
        JobQueue queue = new InMemoryJobQueue();
        BuildPipeline pipeline = new BuildPipeline(builds, queue, new ArduinoCliCompiler(cli), storage, "worker-1");

        try (EphemeralWorkspace ws = EphemeralWorkspace.create()) {
            Path sketch = ws.root().resolve("blink");
            Files.createDirectories(sketch);
            Files.writeString(sketch.resolve("blink.ino"),
                    "void setup() { pinMode(13, OUTPUT); }\nvoid loop() { digitalWrite(13, HIGH); delay(500); digitalWrite(13, LOW); delay(500); }\n");

            String id = pipeline.submit("alice", new CreateBuildRequest("arduino:avr:uno", sketch.toString()), "k-uno", T0);
            BuildJob result = pipeline.processNext(T0).orElseThrow();

            assertEquals(BuildStatus.SUCCEEDED, result.status());
            ArtifactDto artifact = builds.artifact("alice", id);
            assertTrue(artifact.sizeBytes() > 0);
            assertNotNull(artifact.sha256());
            assertEquals(JobState.SUCCEEDED, queue.find(id).orElseThrow().state());
        }
    }

    @Test
    void failingSketchCapturesDiagnosticsAndRequeues() throws Exception {
        String cli = arduinoCli();
        assumeTrue(cli != null && toolchainAvailable(cli), "arduino-cli / AVR core not available");

        ObjectStorage storage = new InMemoryObjectStorage();
        BuildService builds = new BuildService(new InMemoryBuildRepository(), storage);
        JobQueue queue = new InMemoryJobQueue();
        BuildPipeline pipeline = new BuildPipeline(builds, queue, new ArduinoCliCompiler(cli), storage, "worker-1");

        try (EphemeralWorkspace ws = EphemeralWorkspace.create()) {
            Path sketch = ws.root().resolve("broken");
            Files.createDirectories(sketch);
            Files.writeString(sketch.resolve("broken.ino"), "void setup() { this is not valid c++ }\n");

            String id = pipeline.submit("bob", new CreateBuildRequest("arduino:avr:uno", sketch.toString()), "k-bad", T0);
            BuildJob result = pipeline.processNext(T0).orElseThrow();

            assertEquals(BuildStatus.FAILED, result.status());
            assertNotNull(result.error());
            assertTrue(builds.logs("bob", id).stream().anyMatch(l -> l.message().toLowerCase().contains("error")),
                    "compiler diagnostics should be captured in the build log");
            assertEquals(JobState.QUEUED, queue.find(id).orElseThrow().state()); // requeued for retry
        }
    }
}
