package com.microide.backend.build.worker;

import java.time.Instant;

/**
 * Build provenance metadata persisted next to the firmware artifact (MI-117 acceptance: "Core/toolchain
 * version metadata artifact bilan saqlanadi"). Allows reproducing a build and auditing which core/cli produced
 * a given binary. {@link #toJson()} emits a small, field-order-stable JSON document.
 */
public record BuildMetadata(
        String buildId,
        String boardFqbn,
        String firmwareSha256,
        ToolchainInfo toolchain,
        Instant builtAt
) {

    public String toJson() {
        return String.format(
                "{\"buildId\":\"%s\",\"boardFqbn\":\"%s\",\"firmwareSha256\":\"%s\",\"cliVersion\":\"%s\","
                        + "\"coreId\":\"%s\",\"coreVersion\":\"%s\",\"builtAt\":\"%s\"}",
                buildId, boardFqbn, firmwareSha256, toolchain.cliVersion(),
                toolchain.coreId(), toolchain.coreVersion(), builtAt.toString());
    }
}
