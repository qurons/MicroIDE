package com.microide.backend.build.worker.isolation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class WorkerIsolationPolicyTest {

    @Test
    void hardenedDefaultIsCompliant() {
        WorkerIsolationPolicy policy = WorkerIsolationPolicy.hardenedDefault("microide/build-worker:0.1.0");
        assertTrue(policy.isCompliant(), () -> "unexpected violations: " + policy.violations());
    }

    @Test
    void insecurePolicyListsEveryViolation() {
        WorkerIsolationPolicy bad = new WorkerIsolationPolicy(
                "img:latest", false, 0, 0, NetworkMode.BRIDGE, false, 0, false, List.of(), 0, false);
        List<String> v = bad.violations();
        assertFalse(bad.isCompliant());
        assertTrue(v.stream().anyMatch(s -> s.contains("non-root")));
        assertTrue(v.stream().anyMatch(s -> s.contains("memory")));
        assertTrue(v.stream().anyMatch(s -> s.contains("cpu")));
        assertTrue(v.stream().anyMatch(s -> s.contains("network")));
        assertTrue(v.stream().anyMatch(s -> s.contains("read-only")));
        assertTrue(v.stream().anyMatch(s -> s.contains("pinned")));
        assertTrue(v.stream().anyMatch(s -> s.contains("capabilities")));
        assertTrue(v.stream().anyMatch(s -> s.contains("timeout")));
        assertTrue(v.stream().anyMatch(s -> s.contains("auto-remove")));
    }
}
