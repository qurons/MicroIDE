package com.microide.backend.build.worker;

import java.util.function.Consumer;

/** Deterministic {@link Compiler} test double (MI-111) — no arduino-cli needed. */
class FakeCompiler implements Compiler {

    private final boolean succeed;
    private final byte[] firmware;
    private final String message;

    FakeCompiler(boolean succeed, byte[] firmware, String message) {
        this.succeed = succeed;
        this.firmware = firmware;
        this.message = message;
    }

    @Override
    public CompileOutcome compile(CompileRequest request, Consumer<String> logSink) {
        logSink.accept("arduino-cli compile --fqbn " + request.boardFqbn());
        logSink.accept(succeed ? "Sketch uses 1234 bytes" : "error: expected ';' before '}' token");
        return succeed ? CompileOutcome.ok(firmware) : CompileOutcome.fail(message);
    }
}
