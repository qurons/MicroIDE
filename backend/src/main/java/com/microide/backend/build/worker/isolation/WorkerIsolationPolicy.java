package com.microide.backend.build.worker.isolation;

import java.util.ArrayList;
import java.util.List;

/**
 * Declarative isolation policy for a build-worker container (MI-112, ADR-0004). Encodes the hardening rules
 * that keep an untrusted build from touching host secrets/filesystem/network: non-root, resource caps, no
 * egress, read-only root fs, dropped capabilities, no-new-privileges, a bounded timeout and guaranteed
 * cleanup. {@link #violations()} turns these into an enforceable checklist (policy-as-code).
 */
public record WorkerIsolationPolicy(
        String image,
        boolean runAsNonRoot,
        long memoryLimitBytes,
        double cpuLimit,
        NetworkMode network,
        boolean readOnlyRootFs,
        int pidsLimit,
        boolean noNewPrivileges,
        List<String> droppedCapabilities,
        int timeoutSeconds,
        boolean autoRemove
) {

    /** A hardened default: non-root, capped, no egress, read-only, drop-all-caps, 120s timeout, auto-remove. */
    public static WorkerIsolationPolicy hardenedDefault(String image) {
        return new WorkerIsolationPolicy(image, true, 512L * 1024 * 1024, 1.0,
                NetworkMode.NONE, true, 128, true, List.of("ALL"), 120, true);
    }

    public List<String> violations() {
        List<String> v = new ArrayList<>();
        if (image == null || image.isBlank()) {
            v.add("image is required");
        } else if (image.endsWith(":latest") || !image.contains(":")) {
            v.add("image tag must be pinned (no :latest / implicit latest)");
        }
        if (!runAsNonRoot) {
            v.add("container must run as a non-root user");
        }
        if (memoryLimitBytes <= 0) {
            v.add("memory limit is required");
        }
        if (cpuLimit <= 0) {
            v.add("cpu limit is required");
        }
        if (network != NetworkMode.NONE) {
            v.add("network egress must be blocked (network=none)");
        }
        if (!readOnlyRootFs) {
            v.add("root filesystem must be read-only");
        }
        if (pidsLimit <= 0) {
            v.add("PID limit is required");
        }
        if (!noNewPrivileges) {
            v.add("no-new-privileges is required");
        }
        if (droppedCapabilities == null || droppedCapabilities.isEmpty()) {
            v.add("capabilities must be dropped");
        }
        if (timeoutSeconds <= 0) {
            v.add("execution timeout is required");
        }
        if (!autoRemove) {
            v.add("container must auto-remove (cleanup) after the job");
        }
        return List.copyOf(v);
    }

    public boolean isCompliant() {
        return violations().isEmpty();
    }
}
