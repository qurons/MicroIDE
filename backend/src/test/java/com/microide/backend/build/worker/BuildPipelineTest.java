package com.microide.backend.build.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.microide.backend.build.BuildJob;
import com.microide.backend.build.BuildService;
import com.microide.backend.build.BuildService.SourceSnapshotDto;
import com.microide.backend.build.BuildStatus;
import com.microide.backend.build.CreateBuildRequest;
import com.microide.backend.build.InMemoryBuildRepository;
import com.microide.backend.build.api.ArtifactDto;
import com.microide.backend.queue.InMemoryJobQueue;
import com.microide.backend.queue.JobQueue;
import com.microide.backend.queue.JobState;
import com.microide.backend.storage.InMemoryObjectStorage;
import com.microide.backend.storage.ObjectStorage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

/**
 * MI-116 end-to-end + audit hardening tests:
 * source ZIP upload -> queue -> worker -> compile -> artifact + diagnostics, plus
 * SOURCE_NOT_FOUND rejection, ZIP path preservation/traversal/duplicate guards, and terminal failure handling.
 */
class BuildPipelineTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    private static byte[] zipFiles(Map<String, String> files) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            for (Map.Entry<String, String> e : files.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static byte[] zipWithDuplicateEntry() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            zos.putNextEntry(new ZipEntry("src/main.ino"));
            zos.write("void setup(){}\nvoid loop(){}\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("main.ino"));
            zos.write("void setup(){}\nvoid loop(){}\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        return out.toByteArray();
    }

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
    void missingSourceRefFailsTerminallyWithSourceNotFound() {
        ObjectStorage storage = new InMemoryObjectStorage();
        BuildService builds = new BuildService(new InMemoryBuildRepository(), storage);
        JobQueue queue = new InMemoryJobQueue();
        Compiler stubCompiler = (req, onLog) -> {
            throw new AssertionError("Compiler must never run when source snapshot is missing");
        };
        BuildPipeline pipeline = new BuildPipeline(builds, queue, stubCompiler, storage, "worker-1");

        String id = pipeline.submit("alice", new CreateBuildRequest("esp32:esp32:esp32s3", "sources/missing.zip"), "k-missing", T0);
        BuildJob result = pipeline.processNext(T0).orElseThrow();

        assertEquals(BuildStatus.FAILED, result.status());
        assertNotNull(result.error());
        assertTrue(result.error().startsWith("SOURCE_NOT_FOUND"), result.error());
        assertEquals(JobState.DEAD, queue.find(id).orElseThrow().state());
    }

    @Test
    void zipPreservesSubdirectoriesAndStripsLeadingSrc() throws Exception {
        ObjectStorage storage = new InMemoryObjectStorage();
        BuildService builds = new BuildService(new InMemoryBuildRepository(), storage);
        JobQueue queue = new InMemoryJobQueue();
        AtomicReference<Boolean> headerFound = new AtomicReference<>(false);
        AtomicReference<Boolean> inoFound = new AtomicReference<>(false);

        Compiler stubCompiler = (req, onLog) -> {
            try {
                Path sketchDir = Path.of(req.sourceRef());
                inoFound.set(Files.isRegularFile(sketchDir.resolve("sketch.ino"))
                        && Files.readString(sketchDir.resolve("sketch.ino")).contains("UNIQUE_USER_TOKEN_42"));
                headerFound.set(Files.isRegularFile(sketchDir.resolve("drivers/pins.h")));
                onLog.accept("ok");
                return Compiler.CompileOutcome.ok(new byte[] {0x01, 0x02, 0x03, 0x04});
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        };

        BuildPipeline pipeline = new BuildPipeline(builds, queue, stubCompiler, storage, "worker-1");
        byte[] zip = zipFiles(Map.of(
                "src/main.ino", "#include \"drivers/pins.h\"\n// UNIQUE_USER_TOKEN_42\nvoid setup(){}\nvoid loop(){}\n",
                "src/drivers/pins.h", "#define LED_PIN 48\n"));
        SourceSnapshotDto snap = builds.uploadSource("alice", zip);

        String id = pipeline.submit("alice", new CreateBuildRequest("esp32:esp32:esp32s3", snap.sourceRef()), "k-zip", T0);
        BuildJob result = pipeline.processNext(T0).orElseThrow();

        assertEquals(BuildStatus.SUCCEEDED, result.status());
        assertTrue(inoFound.get(), "main .ino should be renamed to sketch.ino with real user code");
        assertTrue(headerFound.get(), "nested subdirectory headers must be preserved");
        assertEquals(JobState.SUCCEEDED, queue.find(id).orElseThrow().state());
    }

    @Test
    void duplicateNormalizedZipPathIsRejectedTerminally() throws Exception {
        ObjectStorage storage = new InMemoryObjectStorage();
        BuildService builds = new BuildService(new InMemoryBuildRepository(), storage);
        JobQueue queue = new InMemoryJobQueue();
        Compiler stubCompiler = (req, onLog) -> {
            throw new AssertionError("Compiler must not run on invalid ZIP");
        };
        BuildPipeline pipeline = new BuildPipeline(builds, queue, stubCompiler, storage, "worker-1");
        SourceSnapshotDto snap = builds.uploadSource("alice", zipWithDuplicateEntry());

        String id = pipeline.submit("alice", new CreateBuildRequest("esp32:esp32:esp32s3", snap.sourceRef()), "k-dup", T0);
        BuildJob result = pipeline.processNext(T0).orElseThrow();

        assertEquals(BuildStatus.FAILED, result.status());
        assertNotNull(result.error());
        assertTrue(result.error().startsWith("INVALID_ARCHIVE"), result.error());
        assertEquals(JobState.DEAD, queue.find(id).orElseThrow().state());
    }

    @Test
    void realUnoBuildProducesStoredArtifact() throws Exception {
        String cli = arduinoCli();
        assumeTrue(cli != null && toolchainAvailable(cli), "arduino-cli / AVR core not available");

        ObjectStorage storage = new InMemoryObjectStorage();
        BuildService builds = new BuildService(new InMemoryBuildRepository(), storage);
        JobQueue queue = new InMemoryJobQueue();
        BuildPipeline pipeline = new BuildPipeline(builds, queue, new ArduinoCliCompiler(cli), storage, "worker-1");

        byte[] zip = zipFiles(Map.of(
                "src/main.ino",
                "void setup() { pinMode(13, OUTPUT); }\nvoid loop() { digitalWrite(13, HIGH); delay(500); digitalWrite(13, LOW); delay(500); }\n"));
        SourceSnapshotDto snap = builds.uploadSource("alice", zip);

        String id = pipeline.submit("alice", new CreateBuildRequest("arduino:avr:uno", snap.sourceRef()), "k-uno", T0);
        BuildJob result = pipeline.processNext(T0).orElseThrow();

        assertEquals(BuildStatus.SUCCEEDED, result.status());
        ArtifactDto artifact = builds.artifact("alice", id);
        assertTrue(artifact.sizeBytes() > 0);
        assertNotNull(artifact.sha256());
        assertEquals(JobState.SUCCEEDED, queue.find(id).orElseThrow().state());
    }

    @Test
    void failingSketchCapturesDiagnosticsAndTerminatesWithoutZombieRetry() throws Exception {
        String cli = arduinoCli();
        assumeTrue(cli != null && toolchainAvailable(cli), "arduino-cli / AVR core not available");

        ObjectStorage storage = new InMemoryObjectStorage();
        BuildService builds = new BuildService(new InMemoryBuildRepository(), storage);
        JobQueue queue = new InMemoryJobQueue();
        BuildPipeline pipeline = new BuildPipeline(builds, queue, new ArduinoCliCompiler(cli), storage, "worker-1");

        byte[] zip = zipFiles(Map.of("src/main.ino", "void setup() { this is not valid c++ }\n"));
        SourceSnapshotDto snap = builds.uploadSource("bob", zip);

        String id = pipeline.submit("bob", new CreateBuildRequest("arduino:avr:uno", snap.sourceRef()), "k-bad", T0);
        BuildJob result = pipeline.processNext(T0).orElseThrow();

        assertEquals(BuildStatus.FAILED, result.status());
        assertNotNull(result.error());
        assertTrue(builds.logs("bob", id).stream().anyMatch(l -> l.message().toLowerCase().contains("error")),
                "compiler diagnostics should be captured in the build log");
        assertEquals(JobState.DEAD, queue.find(id).orElseThrow().state());
    }

    @Test
    void unsupportedBoardFqbnRejectedAtApiBoundaryAndLibraryFlagsAppended() {
        ObjectStorage storage = new InMemoryObjectStorage();
        BuildService builds = new BuildService(new InMemoryBuildRepository(), storage);
        org.junit.jupiter.api.Assertions.assertThrows(
                com.microide.backend.build.BuildException.class,
                () -> builds.create("alice", "k-bad-fqbn", new CreateBuildRequest("evil:unknown:board", "sources/x.zip")));

        ArduinoCliCompiler cli = new ArduinoCliCompiler("arduino-cli");
        java.util.List<String> cmd = cli.buildCommand(
                new Compiler.CompileRequest(
                        "esp32:esp32:esp32s3",
                        "/tmp/sketch",
                        java.util.List.of("/home/microide/locked-libs/arduinojson@7.2.0")),
                "/tmp/out");
        assertTrue(cmd.contains("--library"));
        assertTrue(cmd.contains("/home/microide/locked-libs/arduinojson@7.2.0"));
    }
}
