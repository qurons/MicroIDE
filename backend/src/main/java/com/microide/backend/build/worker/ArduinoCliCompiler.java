package com.microide.backend.build.worker;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Stream;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Production {@link Compiler} that shells out to {@code arduino-cli compile} (MI-111/MI-116/MI-117). In the real
 * deployment it runs inside the isolated build-worker container (MI-112: non-root, {@code --network none},
 * read-only, resource caps, timeout); the binary path is configurable so it can also run against a host
 * install. {@link #buildCommand} is pure and unit tested; the {@link Process} execution and {@link
 * #detectToolchain} are exercised by the MI-116/MI-117 end-to-end tests (which require arduino-cli + the core).
 */
public class ArduinoCliCompiler implements Compiler, ToolchainProbe {

    private final String binary;
    private final ObjectMapper json = new ObjectMapper();

    public ArduinoCliCompiler() {
        this("arduino-cli");
    }

    public ArduinoCliCompiler(String binary) {
        this.binary = binary;
    }

    private static final long COMPILE_TIMEOUT_SECONDS = 120L;
    private static final int MAX_LOG_LINES = 4000;

    @Override
    public CompileOutcome compile(CompileRequest request, Consumer<String> logSink) {
        return compile(request, logSink, () -> false);
    }

    @Override
    public CompileOutcome compile(CompileRequest request, Consumer<String> logSink, BooleanSupplier isCancelled) {
        Path outputDir;
        try {
            outputDir = Files.createTempDirectory("microide-build-");
        } catch (IOException e) {
            return CompileOutcome.fail("cannot create build dir: " + e.getMessage());
        }
        Process process = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(buildCommand(request, outputDir.toString()))
                    .redirectErrorStream(true);
            // Security isolation (P0-02): strip all backend DB/JWT/S3 secrets from compiler child process env.
            sanitizeEnvironment(pb.environment());
            process = pb.start();
            final Process proc = process;
            Thread readerThread = new Thread(() -> {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    int count = 0;
                    while ((line = reader.readLine()) != null) {
                        if (count < MAX_LOG_LINES) {
                            logSink.accept(line);
                        } else if (count == MAX_LOG_LINES) {
                            logSink.accept("[truncated] compiler output exceeded " + MAX_LOG_LINES + " lines");
                        }
                        count++;
                    }
                } catch (IOException ignored) {
                    // process killed on timeout/cancel
                }
            }, "arduino-cli-stdout");
            readerThread.setDaemon(true);
            readerThread.start();

            long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(COMPILE_TIMEOUT_SECONDS);
            boolean finished = false;
            while (System.nanoTime() < deadlineNanos) {
                if (isCancelled != null && isCancelled.getAsBoolean()) {
                    process.destroyForcibly();
                    readerThread.join(1000);
                    logSink.accept("[cancelled] Terminated arduino-cli compiler process");
                    return CompileOutcome.fail("build cancelled");
                }
                if (process.waitFor(250, TimeUnit.MILLISECONDS)) {
                    finished = true;
                    break;
                }
            }
            if (!finished) {
                process.destroyForcibly();
                readerThread.join(1000);
                return CompileOutcome.fail("arduino-cli timed out after " + COMPILE_TIMEOUT_SECONDS + "s");
            }
            readerThread.join(2000);
            int exit = process.exitValue();
            if (exit != 0) {
                return CompileOutcome.fail("arduino-cli exited with code " + exit);
            }
            Path firmware = findArtifact(outputDir);
            return firmware == null
                    ? CompileOutcome.fail("no firmware artifact produced")
                    : CompileOutcome.ok(Files.readAllBytes(firmware));
        } catch (IOException | InterruptedException e) {
            if (process != null) {
                process.destroyForcibly();
            }
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return CompileOutcome.fail("arduino-cli invocation failed: " + e.getMessage());
        } finally {
            deleteQuietly(outputDir);
        }
    }

    private static void sanitizeEnvironment(Map<String, String> env) {
        String path = env.getOrDefault("PATH", "/usr/local/bin:/usr/bin:/bin");
        String home = env.getOrDefault("HOME", "/home/microide");
        String tmp = env.getOrDefault("TMPDIR", "/tmp");
        String arduinoData = env.get("ARDUINO_DIRECTORIES_DATA");
        String arduinoUser = env.get("ARDUINO_DIRECTORIES_USER");
        env.clear();
        env.put("PATH", path);
        env.put("HOME", home);
        env.put("TMPDIR", tmp);
        if (arduinoData != null) env.put("ARDUINO_DIRECTORIES_DATA", arduinoData);
        if (arduinoUser != null) env.put("ARDUINO_DIRECTORIES_USER", arduinoUser);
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
        for (String libPath : request.libraryPaths()) {
            cmd.add("--library");
            cmd.add(libPath);
        }
        cmd.add(request.sourceRef());
        return List.copyOf(cmd);
    }

    private static Path findArtifact(Path dir) throws IOException {
        List<Path> bins;
        List<Path> hexes;
        try (Stream<Path> paths = Files.walk(dir)) {
            List<Path> all = paths.filter(Files::isRegularFile)
                    .sorted(Comparator.comparing(Path::toString))
                    .toList();
            bins = all.stream().filter(p -> p.toString().endsWith(".bin")).toList();
            hexes = all.stream().filter(p -> p.toString().endsWith(".hex")).toList();
        }
        if (!bins.isEmpty()) {
            // Prefer the application image; skip auxiliary ESP32/AVR images (bootloader/partitions/boot_app0/merged).
            // Note: AVR emits `sketch.ino.with_bootloader.bin` alongside `sketch.ino.hex`; do NOT fall back to
            // `with_bootloader.bin` when an application `.hex` exists!
            Path appBin = bins.stream()
                    .filter(p -> {
                        String n = p.getFileName().toString();
                        return !n.contains("bootloader") && !n.contains("partitions")
                                && !n.contains("boot_app0") && !n.contains("merged");
                    })
                    .findFirst()
                    .orElse(null);
            if (appBin != null) {
                return appBin;
            }
        }
        if (!hexes.isEmpty()) {
            return hexes.stream()
                    .filter(p -> !p.getFileName().toString().contains("with_bootloader"))
                    .findFirst()
                    .orElse(hexes.get(0));
        }
        return bins.isEmpty() ? null : bins.get(0);
    }

    @Override
    public ToolchainInfo detectToolchain(String boardFqbn) {
        String vendor = boardFqbn.split(":")[0];
        String cliVersion = readJsonField(runJson("version"), "VersionString");
        JsonNode platforms = runJson("core", "list").path("platforms");
        String coreId = "unknown";
        String coreVersion = "unknown";
        if (platforms.isArray()) {
            for (JsonNode platform : platforms) {
                String id = platform.path("id").asString("");
                if (id.startsWith(vendor + ":")) {
                    coreId = id;
                    coreVersion = platform.path("installed_version").asString("unknown");
                    break;
                }
            }
        }
        return new ToolchainInfo(cliVersion == null ? "unknown" : cliVersion, coreId, coreVersion);
    }

    private JsonNode runJson(String... subcommand) {
        List<String> cmd = new ArrayList<>(List.of(binary));
        cmd.addAll(List.of(subcommand));
        cmd.add("--format");
        cmd.add("json");
        try {
            Process process = new ProcessBuilder(cmd).redirectErrorStream(false).start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (process.waitFor() != 0) {
                return json.createObjectNode();
            }
            return json.readTree(output);
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return json.createObjectNode();
        }
    }

    private String readJsonField(JsonNode node, String field) {
        return node.path(field).asString(null);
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
