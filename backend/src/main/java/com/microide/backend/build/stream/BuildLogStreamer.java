package com.microide.backend.build.stream;

import com.microide.backend.build.BuildLog;
import com.microide.backend.build.BuildRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Build log streaming semantics (MI-115): sequence-id replay from a {@code Last-Event-ID}, de-duplication
 * (events are strictly increasing by {@code seq}) and retention (the underlying store is bounded). The SSE
 * transport in {@code BuildController} sends {@link StreamEvent}s produced here; the reconnect/replay logic is
 * pure and unit-tested so it holds regardless of transport.
 */
@Service
public class BuildLogStreamer {

    private final BuildRepository repository;

    public BuildLogStreamer(BuildRepository repository) {
        this.repository = repository;
    }

    /** One SSE event: monotonic sequence id + data line. */
    public record StreamEvent(long id, String data) {
    }

    /**
     * Events to (re)send for {@code buildId} after the last event id the client acknowledged. A missing/blank
     * {@code lastEventId} replays the whole retained buffer; otherwise only strictly-newer events are returned,
     * which is what lets a reconnecting client resume without gaps or duplicates.
     */
    public List<StreamEvent> replay(String buildId, String lastEventId) {
        long after = parseLastEventId(lastEventId);
        List<StreamEvent> events = new ArrayList<>();
        for (BuildLog log : repository.logsSince(buildId, after)) {
            events.add(new StreamEvent(log.seq(), log.message()));
        }
        return List.copyOf(events);
    }

    static long parseLastEventId(String value) {
        if (value == null || value.isBlank()) {
            return -1L;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return -1L;
        }
    }
}
