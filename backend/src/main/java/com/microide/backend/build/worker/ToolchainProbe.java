package com.microide.backend.build.worker;

/**
 * Optional capability of a {@link Compiler} to report the toolchain/core versions used for a build (MI-117).
 * Implemented by {@link ArduinoCliCompiler} (which can query arduino-cli); test fakes may omit it, in which
 * case the pipeline records {@link ToolchainInfo#unknown()}.
 */
public interface ToolchainProbe {
    ToolchainInfo detectToolchain(String boardFqbn);
}
