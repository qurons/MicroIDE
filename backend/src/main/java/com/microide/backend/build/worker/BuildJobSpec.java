package com.microide.backend.build.worker;

/**
 * The build job payload the worker consumes (MI-111). Encoded as {@code ownerId|boardFqbn|sourceRef} in the
 * queue job payload (a deliberately simple, dependency-free format; a real deployment uses JSON/DB columns).
 */
public record BuildJobSpec(String ownerId, String boardFqbn, String sourceRef) {

    public static BuildJobSpec parse(String payload) {
        if (payload == null) {
            throw new IllegalArgumentException("payload is null");
        }
        String[] parts = payload.split("\\|", -1);
        if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) {
            throw new IllegalArgumentException("expected ownerId|boardFqbn|sourceRef, got: " + payload);
        }
        return new BuildJobSpec(parts[0], parts[1], parts[2]);
    }
}
