package com.microide.backend.build.worker;

import java.util.function.Consumer;

/**
 * Firmware compiler port (MI-111). The worker depends only on this interface, so the concrete toolchain
 * (arduino-cli in an isolated container, a future local runner, or a test fake) is swappable. Implementations
 * stream human-readable build log lines to {@code logSink} and return a {@link CompileOutcome}.
 */
public interface Compiler {

    record CompileRequest(String boardFqbn, String sourceRef) {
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
}
