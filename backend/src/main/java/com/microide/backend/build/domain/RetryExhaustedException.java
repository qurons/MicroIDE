package com.microide.backend.build.domain;

/** Thrown when a RETRY is requested but the attempt budget is exhausted (MI-110 retry semantics). */
public class RetryExhaustedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public RetryExhaustedException(String buildId, int attempts, int maxAttempts) {
        super("build " + buildId + " exhausted retries (" + attempts + "/" + maxAttempts + ")");
    }
}
