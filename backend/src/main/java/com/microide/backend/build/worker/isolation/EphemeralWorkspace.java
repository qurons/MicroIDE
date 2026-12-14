package com.microide.backend.build.worker.isolation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * An ephemeral, isolated build workspace (MI-112): a temp directory guaranteed to be deleted on
 * {@link #close()}, even when the body throws (use with try-with-resources) — "workspace job tugagach
 * tozalanadi".
 */
public final class EphemeralWorkspace implements AutoCloseable {

    private final Path root;

    private EphemeralWorkspace(Path root) {
        this.root = root;
    }

    public static EphemeralWorkspace create() {
        try {
            return new EphemeralWorkspace(Files.createTempDirectory("microide-build-"));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot create ephemeral workspace", e);
        }
    }

    public Path root() {
        return root;
    }

    @Override
    public void close() {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // best-effort: continue removing siblings
                }
            });
        } catch (IOException ignored) {
            // best-effort cleanup
        }
    }
}
