package com.microide.backend.build.worker.isolation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns a {@link WorkerIsolationPolicy} into a concrete {@code docker run} argv (MI-112). Enforces the
 * hardening flags (non-root user, memory/cpu/pids caps, {@code --network none}, {@code --read-only}, tmpfs
 * workspace, {@code --cap-drop ALL}, {@code --security-opt no-new-privileges}, {@code --stop-timeout},
 * {@code --rm}) and refuses to forward secret-like environment variables into the container (host secrets
 * never reach an untrusted build).
 */
public final class ContainerRunSpec {

    private static final List<String> SECRET_KEY_PARTS =
            List.of("password", "secret", "token", "apikey", "api_key", "credential", "private_key", "authorization");

    private ContainerRunSpec() {
    }

    public static List<String> dockerRunArgs(String jobName, WorkerIsolationPolicy policy,
            Map<String, String> env, List<String> command) {
        List<String> args = new ArrayList<>();
        args.add("docker");
        args.add("run");
        args.add("--rm");                                    // cleanup
        args.add("--name");
        args.add(jobName);
        args.add("--user");
        args.add("65534:65534");                             // nobody:nogroup (non-root)
        args.add("--memory");
        args.add(String.valueOf(policy.memoryLimitBytes()));
        args.add("--cpus");
        args.add(String.valueOf(policy.cpuLimit()));
        args.add("--pids-limit");
        args.add(String.valueOf(policy.pidsLimit()));
        args.add("--network");
        args.add("none");                                    // egress blocked
        args.add("--read-only");                             // immutable root fs
        args.add("--tmpfs");
        args.add("/workspace:size=" + (policy.memoryLimitBytes() / 1024) + "k,mode=1700"); // ephemeral scratch
        args.add("--security-opt");
        args.add("no-new-privileges");
        for (String cap : policy.droppedCapabilities()) {
            args.add("--cap-drop");
            args.add(cap);
        }
        args.add("--stop-timeout");
        args.add(String.valueOf(policy.timeoutSeconds()));
        if (env != null) {
            for (Map.Entry<String, String> e : env.entrySet()) {
                if (isSecretKey(e.getKey())) {
                    continue; // host secrets are never passed to the build container
                }
                args.add("--env");
                args.add(e.getKey() + "=" + e.getValue());
            }
        }
        args.add(policy.image());
        if (command != null) {
            args.addAll(command);
        }
        return List.copyOf(args);
    }

    static boolean isSecretKey(String key) {
        String lower = key.toLowerCase(Locale.ROOT);
        return SECRET_KEY_PARTS.stream().anyMatch(lower::contains);
    }
}
