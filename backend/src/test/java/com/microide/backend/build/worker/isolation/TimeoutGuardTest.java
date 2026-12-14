package com.microide.backend.build.worker.isolation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class TimeoutGuardTest {

    @Test
    void completesWithinLimit() {
        TimeoutGuard.Result<Integer> result = TimeoutGuard.run(1000, () -> 42);
        assertFalse(result.timedOut());
        assertEquals(42, result.value());
    }

    @Test
    void timesOutAndInterruptsRunawayTask() throws Exception {
        AtomicBoolean interrupted = new AtomicBoolean();
        CountDownLatch released = new CountDownLatch(1);

        TimeoutGuard.Result<String> result = TimeoutGuard.run(100, () -> {
            try {
                Thread.sleep(5000);
                return "late";
            } catch (InterruptedException e) {
                interrupted.set(true);
                released.countDown();
                throw e;
            }
        });

        assertTrue(result.timedOut());
        assertTrue(released.await(2, TimeUnit.SECONDS), "runaway task was interrupted");
        assertTrue(interrupted.get());
    }

    @Test
    void reportsTaskError() {
        TimeoutGuard.Result<String> result = TimeoutGuard.run(1000, () -> {
            throw new IllegalStateException("nope");
        });
        assertFalse(result.timedOut());
        assertNotNull(result.error());
    }
}
