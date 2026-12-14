package com.microide.backend.shared.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Micrometer metrics for the cloud build pipeline (MI-153): tracks build creation, terminal outcomes
 * (succeeded/failed/cancelled), build duration timer, and live queue depth gauge.
 */
@Component
public class BuildMetrics {

    public static final String BUILDS_CREATED = "microide.builds.created";
    public static final String BUILDS_COMPLETED = "microide.builds.completed";
    public static final String BUILD_DURATION = "microide.builds.duration";
    public static final String QUEUE_DEPTH = "microide.queue.depth";

    private final MeterRegistry registry;
    private final Counter createdCounter;
    private final Timer durationTimer;

    public BuildMetrics() {
        this(new SimpleMeterRegistry());
    }

    public BuildMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.createdCounter = Counter.builder(BUILDS_CREATED)
                .description("Total cloud builds submitted")
                .register(registry);
        this.durationTimer = Timer.builder(BUILD_DURATION)
                .description("Cloud build execution duration")
                .register(registry);
    }

    public void recordCreated() {
        createdCounter.increment();
    }

    public void recordCompleted(String outcome, Duration duration) {
        Counter.builder(BUILDS_COMPLETED)
                .tag("outcome", outcome == null ? "unknown" : outcome.toLowerCase())
                .description("Cloud builds reaching a terminal status")
                .register(registry)
                .increment();
        if (duration != null && !duration.isNegative()) {
            durationTimer.record(duration);
        }
    }

    public void bindQueueDepth(Supplier<Number> depthSupplier) {
        Gauge.builder(QUEUE_DEPTH, depthSupplier)
                .description("Current number of queued jobs awaiting a worker")
                .register(registry);
    }

    public MeterRegistry registry() {
        return registry;
    }
}
