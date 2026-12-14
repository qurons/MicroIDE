package com.microide.backend.build;

/** Body for creating a build (MI-114). Idempotency is supplied via the {@code Idempotency-Key} header. */
public record CreateBuildRequest(String boardFqbn, String sourceRef) {
}
