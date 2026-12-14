package com.microide.backend.build.worker.isolation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ContainerRunSpecTest {

    @Test
    void runArgsEnforceHardeningAndBlockSecrets() {
        List<String> args = ContainerRunSpec.dockerRunArgs(
                "job-1",
                WorkerIsolationPolicy.hardenedDefault("microide/build-worker:0.1.0"),
                Map.of("SAFE", "1", "DB_PASSWORD", "s3cr3t", "AWS_SECRET_ACCESS_KEY", "x"),
                List.of("worker", "--job", "1"));

        // hardening flags
        assertTrue(args.contains("--rm"));
        assertTrue(args.contains("--user") && args.contains("65534:65534"));
        assertTrue(args.contains("--memory"));
        assertTrue(args.contains("--cpus"));
        assertTrue(args.contains("--pids-limit"));
        assertTrue(args.contains("--network") && args.contains("none"));
        assertTrue(args.contains("--read-only"));
        assertTrue(args.contains("--security-opt") && args.contains("no-new-privileges"));
        assertTrue(args.contains("--cap-drop") && args.contains("ALL"));
        assertTrue(args.contains("--stop-timeout"));

        // safe env forwarded, secrets never
        assertTrue(args.contains("SAFE=1"));
        assertFalse(args.stream().anyMatch(a -> a.contains("DB_PASSWORD")));
        assertFalse(args.stream().anyMatch(a -> a.contains("AWS_SECRET")));

        // image + command tail
        assertTrue(args.contains("microide/build-worker:0.1.0"));
        assertEquals("1", args.get(args.size() - 1));
    }

    @Test
    void secretKeyDetection() {
        assertTrue(ContainerRunSpec.isSecretKey("JWT_SECRET"));
        assertTrue(ContainerRunSpec.isSecretKey("api_key"));
        assertFalse(ContainerRunSpec.isSecretKey("BOARD_FQBN"));
    }
}
