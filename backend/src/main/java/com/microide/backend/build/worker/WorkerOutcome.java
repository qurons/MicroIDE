package com.microide.backend.build.worker;

import com.microide.backend.build.BuildStatus;
import java.util.List;

/**
 * Result of one {@link BuildWorker} pass (MI-111): the final build state, captured log lines and whether an
 * artifact was stored. {@code status} is {@code null} when the job payload was rejected before a build started.
 */
public record WorkerOutcome(String buildId, BuildStatus status, List<String> logs, String message, boolean artifactStored) {
}
