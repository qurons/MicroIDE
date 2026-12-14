package com.microide.backend.build.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microide.backend.build.InMemoryBuildRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

class BuildLogStreamerTest {

    private final InMemoryBuildRepository repo = new InMemoryBuildRepository();
    private final BuildLogStreamer streamer = new BuildLogStreamer(repo);

    private void seed(int n) {
        for (int i = 0; i < n; i++) {
            repo.appendLog("b1", "INFO", "line-" + i);
        }
    }

    @Test
    void replaysWholeBufferFromScratch() {
        seed(3);
        List<BuildLogStreamer.StreamEvent> events = streamer.replay("b1", null);
        assertEquals(List.of(0L, 1L, 2L), events.stream().map(BuildLogStreamer.StreamEvent::id).toList());
        assertEquals("line-0", events.get(0).data());
    }

    @Test
    void resumesAfterLastEventId() {
        seed(5);
        List<BuildLogStreamer.StreamEvent> events = streamer.replay("b1", "2");
        assertEquals(List.of(3L, 4L), events.stream().map(BuildLogStreamer.StreamEvent::id).toList());
    }

    @Test
    void invalidLastEventIdReplaysAll() {
        seed(2);
        assertEquals(2, streamer.replay("b1", "not-a-number").size());
    }

    @Test
    void sequenceIdsAreMonotonicAndDistinct() {
        seed(10);
        List<Long> ids = streamer.replay("b1", "-1").stream().map(BuildLogStreamer.StreamEvent::id).toList();
        assertEquals(ids.stream().distinct().count(), ids.size());
        for (int i = 1; i < ids.size(); i++) {
            assertTrue(ids.get(i) > ids.get(i - 1));
        }
    }

    @Test
    void retentionCapsBufferButKeepsMonotonicSequence() {
        seed(1005); // MAX_LOGS_PER_BUILD = 1000
        assertEquals(1000, repo.logs("b1").size());
        // eviction drops the oldest, but sequence ids keep increasing → resume stays unambiguous
        assertEquals(1004, repo.logs("b1").get(999).seq());
        List<BuildLogStreamer.StreamEvent> tail = streamer.replay("b1", "1003");
        assertEquals(List.of(1004L), tail.stream().map(BuildLogStreamer.StreamEvent::id).toList());
    }
}
