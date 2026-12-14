package com.microide.backend.build.worker;

/** Detected build toolchain versions (MI-117), stored as artifact metadata. */
public record ToolchainInfo(String cliVersion, String coreId, String coreVersion) {

    public static ToolchainInfo unknown() {
        return new ToolchainInfo("unknown", "unknown", "unknown");
    }
}
