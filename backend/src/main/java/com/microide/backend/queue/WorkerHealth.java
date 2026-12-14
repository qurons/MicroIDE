package com.microide.backend.queue;

/** Worker health snapshot (MI-113): how many jobs a worker currently holds under lease. */
public record WorkerHealth(String workerId, int leasedJobs) {
}
