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
import com.microide.backend.build.worker.isolation.EphemeralWorkspace;
import com.microide.backend.queue.InMemoryJobQueue;
import com.microide.backend.queue.JobQueue;
import com.microide.backend.queue.JobState;
import com.microide.backend.storage.InMemoryObjectStorage;
import com.microide.backend.storage.ObjectStorage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

/**
 * MI-117: ESP32-S3 cloud build end-to-end with the real arduino-cli toolchain, asserting the firmware artifact
 * AND the core/toolchain version metadata stored alongside it. Skips when arduino-cli or the esp32 core is absent.
 */
class BuildPipelineEspressifTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    private static String arduinoCli() {
        for (String candidate : new String[] {"/opt/homebrew/bin/arduino-cli", "/usr/local/bin/arduino-cli", "arduino-cli"}) {
            if (candidate.equals("arduino-cli") || Files.exists(Path.of(candidate))) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean esp32CoreInstalled(String cli) {
        try {
            Process p = new ProcessBuilder(cli, "core", "list", "--format", "json").redirectErrorStream(true).start();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = p.getInputStream()) {
                in.transferTo(out);
            }
            return p.waitFor() == 0 && out.toString(StandardCharsets.UTF_8).contains("esp32:esp32");
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void realEsp32S3BuildStoresArtifactAndToolchainMetadata() throws Exception {
        String cli = arduinoCli();
        assumeTrue(cli != null && esp32CoreInstalled(cli), "arduino-cli / esp32 core not available");

        ObjectStorage storage = new InMemoryObjectStorage();
        BuildService builds = new BuildService(new InMemoryBuildRepository(), storage);
        JobQueue queue = new InMemoryJobQueue();
        BuildPipeline pipeline = new BuildPipeline(builds, queue, new ArduinoCliCompiler(cli), storage, "worker-1");

        ByteArrayOutputStream zipOut = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipOut)) {
            zos.putNextEntry(new ZipEntry("src/sensor.ino"));
            zos.write("void setup() { Serial.begin(115200); }\nvoid loop() { Serial.println(millis()); delay(1000); }\n"
                    .getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        SourceSnapshotDto snap = builds.uploadSource("carol", zipOut.toByteArray());

        String id = pipeline.submit("carol",
                new CreateBuildRequest("esp32:esp32:esp32s3", snap.sourceRef()), "k-esp", T0);
        BuildJob result = pipeline.processNext(T0).orElseThrow();

        assertEquals(BuildStatus.SUCCEEDED, result.status());
        ArtifactDto artifact = builds.artifact("carol", id);
        assertTrue(artifact.sizeBytes() > 0);
        assertNotNull(artifact.sha256());
        assertEquals(JobState.SUCCEEDED, queue.find(id).orElseThrow().state());

        byte[] meta = storage.get("carol", BuildPipeline.metadataKey(id));
        String json = new String(meta, StandardCharsets.UTF_8);
        assertTrue(json.contains("\"coreId\":\"esp32:esp32\""), json);
        assertTrue(json.contains("\"coreVersion\":\""), json);
        assertTrue(json.contains("\"cliVersion\":\""), json);
        assertTrue(json.contains(artifact.sha256()), "metadata firmware sha matches artifact");
    }
}
