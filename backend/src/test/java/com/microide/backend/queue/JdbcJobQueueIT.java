package com.microide.backend.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * MI-113 durable PostgreSQL queue integration test: verifies atomic {@code FOR UPDATE SKIP LOCKED} under
 * 8-thread concurrent claims, lease expiry recovery, retry → DEAD dead-letter, and queue depth against real
 * PostgreSQL 17 (Testcontainers).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "spring.autoconfigure.exclude=")
@Testcontainers
class JdbcJobQueueIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager txManager;

    private JdbcJobQueue queue;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM job_queue");
        queue = new JdbcJobQueue(jdbc, txManager);
    }

    @Test
    void concurrentSkipLockedClaimsEveryJobExactlyOnce() throws Exception {
        Instant t0 = Instant.parse("2026-12-14T14:00:00Z");
        int totalJobs = 24;
        for (int i = 0; i < totalJobs; i++) {
            queue.enqueue("job-" + i, "build", "alice|esp32:esp32:esp32s3|main.ino", 3, t0.plusMillis(i));
        }
        assertEquals(totalJobs, queue.queuedCount());

        Set<String> claimedIds = ConcurrentHashMap.newKeySet();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Integer>> workers = new ArrayList<>();
            for (int w = 0; w < 8; w++) {
                String workerId = "worker-" + w;
                workers.add(() -> {
                    int count = 0;
                    while (true) {
                        Optional<Job> claimed = queue.claim(workerId, t0.plusSeconds(1), Duration.ofMinutes(2));
                        if (claimed.isEmpty()) {
                            return count;
                        }
                        assertTrue(claimedIds.add(claimed.get().id()), "duplicate claim: " + claimed.get().id());
                        count++;
                    }
                });
            }
            int totalClaimed = 0;
            for (Future<Integer> f : pool.invokeAll(workers)) {
                totalClaimed += f.get();
            }
            assertEquals(totalJobs, totalClaimed);
            assertEquals(totalJobs, claimedIds.size());
            assertEquals(0, queue.queuedCount());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void leaseExpiryRequeuesThenExhaustedRetriesMoveToDeadLetter() {
        Instant t0 = Instant.parse("2026-12-14T15:00:00Z");
        queue.enqueue("j-crash", "build", "alice|arduino:avr:uno|blink.ino", 2, t0);

        Job first = queue.claim("w1", t0, Duration.ofSeconds(30)).orElseThrow();
        assertEquals(1, first.attempts());
        assertEquals(1, queue.workerHealth(t0.plusSeconds(10)).size());
        assertTrue(queue.heartbeat("j-crash", "w1", t0.plusSeconds(20), Duration.ofSeconds(30)));

        // Worker crashes -> lease expires at t0 + 50s -> reaped back to QUEUED (attempts=1 < max=2)
        int reaped = queue.reapExpiredLeases(t0.plusSeconds(51));
        assertEquals(1, reaped);
        assertEquals(JobState.QUEUED, queue.find("j-crash").orElseThrow().state());

        // Second claim fails -> attempts=2 == maxAttempts -> DEAD dead-letter
        Job second = queue.claim("w2", t0.plusSeconds(52), Duration.ofSeconds(30)).orElseThrow();
        assertEquals(2, second.attempts());
        assertTrue(queue.fail("j-crash", "w2", "compiler exit 1", t0.plusSeconds(55)));
        assertEquals(JobState.DEAD, queue.find("j-crash").orElseThrow().state());
    }
}
