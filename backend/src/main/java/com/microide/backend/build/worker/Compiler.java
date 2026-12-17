package com.microide.backend.build.worker;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Firmware compiler port (MI-111 / P1-05 / P1-07). The worker depends only on this interface, so the concrete
 * toolchain (arduino-cli in an isolated container, a future local runner, or a test fake) is swappable.
 * Implementations stream human-readable build log lines to {@code logSink}, honor {@code isCancelled} to
 * terminate in-flight processes promptly, and accept materialized {@code libraryPaths}.
 */
public interface Compiler {

    record CompileRequest(String boardFqbn, String sourceRef, List<String> libraryPaths) {
        public CompileRequest {
            libraryPaths = libraryPaths == null ? List.of() : List.copyOf(libraryPaths);
        }

        public CompileRequest(String boardFqbn, String sourceRef) {
            this(boardFqbn, sourceRef, List.of());
        }
    }

    record CompileOutcome(boolean success, byte[] firmware, String message) {
        public static CompileOutcome ok(byte[] firmware) {
            return new CompileOutcome(true, firmware, "compiled");
        }

        public static CompileOutcome fail(String message) {
            return new CompileOutcome(false, new byte[0], message);
        }
    }

    CompileOutcome compile(CompileRequest request, Consumer<String> logSink);

    /** Compiles with cooperative mid-build cancellation signal (P1-05). */
    default CompileOutcome compile(CompileRequest request, Consumer<String> logSink, BooleanSupplier isCancelled) {
        return compile(request, logSink);
    }
}
