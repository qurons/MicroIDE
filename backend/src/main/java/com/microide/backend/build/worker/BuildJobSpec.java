package com.microide.backend.build.worker;

/**
 * The build job payload the worker consumes (MI-111 / MI-153). Encoded as
 * {@code ownerId|boardFqbn|sourceRef} or {@code ownerId|boardFqbn|sourceRef|correlationId} in the queue
 * job payload so API correlation IDs propagate end-to-end into worker execution.
 */
public record BuildJobSpec(String ownerId, String boardFqbn, String sourceRef, String correlationId) {

    public BuildJobSpec(String ownerId, String boardFqbn, String sourceRef) {
        this(ownerId, boardFqbn, sourceRef, null);
    }

    public String encode() {
        return correlationId == null || correlationId.isBlank()
                ? ownerId + "|" + boardFqbn + "|" + sourceRef
                : ownerId + "|" + boardFqbn + "|" + sourceRef + "|" + correlationId;
    }

    public static BuildJobSpec parse(String payload) {
        if (payload == null) {
            throw new IllegalArgumentException("payload is null");
        }
        String[] parts = payload.split("\\|", -1);
        if ((parts.length != 3 && parts.length != 4)
                || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) {
            throw new IllegalArgumentException("expected ownerId|boardFqbn|sourceRef[|correlationId], got: " + payload);
        }
        String cid = parts.length == 4 && !parts[3].isBlank() ? parts[3] : null;
        return new BuildJobSpec(parts[0], parts[1], parts[2], cid);
    }
}
