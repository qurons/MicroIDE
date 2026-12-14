package com.microide.backend.build.worker;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Production {@link Compiler} that shells out to {@code arduino-cli compile} (MI-111). Runs inside the isolated
 * build-worker container where {@code arduino-cli} is on PATH with a pinned version; the toolchain version is
 * fixed by the container image tag (immutable), not by this constant. {@link #buildCommand} is pure and unit
 * tested; the {@link Process} execution is the hardware/CI boundary validated in MI-155.
 */
public class ArduinoCliCompiler implements Compiler {

    @Override
    public CompileOutcome compile(CompileRequest request, Consumer<String> logSink) {
        Path outputDir;
        try {
            outputDir = Files.createTempDirectory("microide-build-");
        } catch (IOException e) {
            return CompileOutcome.fail("cannot create build dir: " + e.getMessage());
        }
        try {
            Process process = new ProcessBuilder(buildCommand(request, outputDir.toString()))
                    .redirectErrorStream(true)
                    .start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    logSink.accept(line);
                }
            }
            int exit = process.waitFor();
            if (exit != 0) {
                return CompileOutcome.fail("arduino-cli exited with code " + exit);
            }
            Path firmware = findArtifact(outputDir);
            return firmware == null
                    ? CompileOutcome.fail("no firmware .bin produced")
                    : CompileOutcome.ok(Files.readAllBytes(firmware));
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return CompileOutcome.fail("arduino-cli invocation failed: " + e.getMessage());
        } finally {
            deleteQuietly(outputDir);
        }
    }

    /** The exact argv passed to the process — pure so it can be asserted without arduino-cli installed. */
    static List<String> buildCommand(CompileRequest request, String outputDir) {
        return List.of(
                "arduino-cli", "compile",
                "--fqbn", request.boardFqbn(),
                "--build-path", outputDir,
                "--warnings", "all",
                "--clean",
                request.sourceRef());
    }

    private static Path findArtifact(Path dir) throws IOException {
        try (Stream<Path> paths = Files.walk(dir)) {
            return paths.filter(p -> p.toString().endsWith(".bin")).findFirst().orElse(null);
        }
    }

    private static void deleteQuietly(Path dir) {
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // best-effort cleanup
                }
            });
        } catch (IOException ignored) {
            // best-effort cleanup
        }
    }
}
