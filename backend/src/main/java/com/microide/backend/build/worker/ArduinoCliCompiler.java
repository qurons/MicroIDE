package com.microide.backend.build.worker;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Production {@link Compiler} that shells out to {@code arduino-cli compile} (MI-111/MI-116). In the real
 * deployment it runs inside the isolated build-worker container (MI-112: non-root, {@code --network none},
 * read-only, resource caps, timeout); the binary path is configurable so it can also run against a host
 * install. {@link #buildCommand} is pure and unit tested; the {@link Process} execution is exercised by the
 * MI-116 end-to-end build test (which requires arduino-cli + the target core installed).
 */
public class ArduinoCliCompiler implements Compiler {

    private final String binary;

    public ArduinoCliCompiler() {
        this("arduino-cli");
    }

    public ArduinoCliCompiler(String binary) {
        this.binary = binary;
    }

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
                    ? CompileOutcome.fail("no firmware artifact produced")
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

    /** The exact argv passed to the process — pure so it can be asserted without running arduino-cli. */
    List<String> buildCommand(CompileRequest request, String outputDir) {
        List<String> cmd = new ArrayList<>();
        cmd.add(binary);
        cmd.add("compile");
        cmd.add("--fqbn");
        cmd.add(request.boardFqbn());
        cmd.add("--build-path");
        cmd.add(outputDir);
        cmd.add("--warnings");
        cmd.add("all");
        cmd.add("--clean");
        cmd.add(request.sourceRef());
        return List.copyOf(cmd);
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
