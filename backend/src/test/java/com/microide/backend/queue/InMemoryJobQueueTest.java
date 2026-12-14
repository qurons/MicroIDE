package com.microide.backend.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class InMemoryJobQueueTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");
    private static final Duration LEASE = Duration.ofSeconds(60);

    @Test
    void claimLeasesJobToWorker() {
        InMemoryJobQueue q = new InMemoryJobQueue();
        q.enqueue("j1", "build", "payload", 3, T0);
        Optional<Job> claimed = q.claim("w1", T0, LEASE);
        assertTrue(claimed.isPresent());
        assertEquals(JobState.LEASED, claimed.get().state());
        assertEquals("w1", claimed.get().workerId());
        assertEquals(T0.plus(LEASE), claimed.get().leaseExpiresAt());
    }

    @Test
    void singleJobCannotBeClaimedTwice() {
        InMemoryJobQueue q = new InMemoryJobQueue();
        q.enqueue("j1", "build", "p", 3, T0);
        assertTrue(q.claim("w1", T0, LEASE).isPresent());
        assertFalse(q.claim("w2", T0, LEASE).isPresent());
    }

    @Test
    void concurrentWorkersNeverDoubleClaim() throws Exception {
        InMemoryJobQueue q = new InMemoryJobQueue();
        int jobs = 40;
        for (int i = 0; i < jobs; i++) {
            q.enqueue("j" + i, "build", "p", 3, T0);
        }
        List<String> claimed = Collections.synchronizedList(new ArrayList<>());
        int workers = 8;
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        CountDownLatch start = new CountDownLatch(1);
        List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
        for (int w = 0; w < workers; w++) {
            String workerId = "w" + w;
            futures.add(pool.submit(() -> {
                start.await();
                Optional<Job> job;
                while ((job = q.claim(workerId, T0, LEASE)).isPresent()) {
                    claimed.add(job.get().id());
                }
                return null;
            }));
        }
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        for (java.util.concurrent.Future<?> f : futures) {
            f.get(); // rethrow any worker exception
        }
        assertEquals(jobs, claimed.size(), "every job claimed exactly once");
        assertEquals(jobs, claimed.stream().distinct().count(), "no double claim");
    }

    @Test
    void heartbeatExtendsLease() {
        InMemoryJobQueue q = new InMemoryJobQueue();
        q.enqueue("j1", "build", "p", 3, T0);
        q.claim("w1", T0, LEASE);
        assertTrue(q.heartbeat("j1", "w1", T0.plusSeconds(30), LEASE));
        assertEquals(T0.plusSeconds(90), q.find("j1").orElseThrow().leaseExpiresAt());
        assertFalse(q.heartbeat("j1", "w2", T0.plusSeconds(31), LEASE)); // wrong worker
    }

    @Test
    void expiredLeaseIsReapedForRetryThenDeadLetter() {
        InMemoryJobQueue q = new InMemoryJobQueue();
        q.enqueue("j1", "build", "p", 2, T0);
        q.claim("w1", T0, LEASE);
        // worker crashes; lease expires → reaped back to QUEUED with an attempt counted
        assertEquals(1, q.reapExpiredLeases(T0.plusSeconds(61)));
        Job afterFirst = q.find("j1").orElseThrow();
        assertEquals(JobState.QUEUED, afterFirst.state());
        assertEquals(1, afterFirst.attempts());
        // second crash past maxAttempts → DEAD (dead-letter)
        q.claim("w1", T0, LEASE);
        assertEquals(1, q.reapExpiredLeases(T0.plusSeconds(61)));
        assertEquals(JobState.DEAD, q.find("j1").orElseThrow().state());
    }

    @Test
    void failRetriesUntilDead() {
        InMemoryJobQueue q = new InMemoryJobQueue();
        q.enqueue("j1", "build", "p", 2, T0);
        q.claim("w1", T0, LEASE);
        assertTrue(q.fail("j1", "w1", "compile error", T0));
        Job retried = q.find("j1").orElseThrow();
        assertEquals(JobState.QUEUED, retried.state());
        assertEquals(1, retried.attempts());
        q.claim("w1", T0, LEASE);
        q.fail("j1", "w1", "compile error", T0);
        assertEquals(JobState.DEAD, q.find("j1").orElseThrow().state());
    }

    @Test
    void completeSucceedsAndCancelStopsWork() {
        InMemoryJobQueue q = new InMemoryJobQueue();
        q.enqueue("ok", "build", "p", 3, T0);
        q.claim("w1", T0, LEASE);
        assertTrue(q.complete("ok", "w1", T0));
        assertEquals(JobState.SUCCEEDED, q.find("ok").orElseThrow().state());

        q.enqueue("c1", "build", "p", 3, T0);
        assertTrue(q.cancel("c1", T0));
        assertEquals(JobState.CANCELLED, q.find("c1").orElseThrow().state());
        assertFalse(q.cancel("c1", T0)); // already terminal
    }

    @Test
    void workerHealthCountsActiveLeases() {
        InMemoryJobQueue q = new InMemoryJobQueue();
        q.enqueue("a", "build", "p", 3, T0);
        q.enqueue("b", "build", "p", 3, T0);
        q.claim("w1", T0, LEASE);
        q.claim("w1", T0, LEASE);
        List<WorkerHealth> health = q.workerHealth(T0);
        assertEquals(1, health.size());
        assertEquals("w1", health.get(0).workerId());
        assertEquals(2, health.get(0).leasedJobs());
    }
}
