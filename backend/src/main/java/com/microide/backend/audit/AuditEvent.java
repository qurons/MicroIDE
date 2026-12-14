package com.microide.backend.audit;

import java.time.Instant;

/**
 * Immutable security audit record (MI-151). Carries only identifiers and outcome — NEVER tokens,
 * passwords, secrets, or user source code.
 */
public record AuditEvent(
        Instant at,
        String actorId,
        String action,
        String resourceType,
        String resourceId,
        AuditOutcome outcome,
        String correlationId
) {
    public enum AuditOutcome {
        SUCCESS,
        DENIED,
        FAILURE
    }
}
