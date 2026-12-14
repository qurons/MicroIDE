package com.microide.backend.audit;

import com.microide.backend.shared.web.CorrelationIds;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

/**
 * Structured security audit logger (MI-151). Emits machine-parseable audit lines via SLF4J and retains a
 * bounded in-memory ring of recent events for verification/inspection without leaking credentials or payloads.
 */
@Component
public class AuditLogger {

    private static final Logger LOG = LoggerFactory.getLogger("com.microide.audit");
    private static final int MAX_RETAINED = 500;

    private final Clock clock;
    private final Deque<AuditEvent> recent = new ArrayDeque<>();

    public AuditLogger() {
        this(Clock.systemUTC());
    }

    public AuditLogger(Clock clock) {
        this.clock = clock;
    }

    public AuditEvent record(
            String actorId,
            String action,
            String resourceType,
            String resourceId,
            AuditEvent.AuditOutcome outcome) {
        String cid = MDC.get(CorrelationIds.MDC_KEY);
        AuditEvent event = new AuditEvent(
                clock.instant(),
                actorId == null || actorId.isBlank() ? "anonymous" : actorId,
                action,
                resourceType,
                resourceId == null ? "-" : resourceId,
                outcome,
                cid == null ? "-" : cid);
        LOG.info("AUDIT action={} actor={} resource={}:{} outcome={} cid={}",
                event.action(), event.actorId(), event.resourceType(), event.resourceId(),
                event.outcome(), event.correlationId());
        synchronized (recent) {
            if (recent.size() >= MAX_RETAINED) {
                recent.removeFirst();
            }
            recent.addLast(event);
        }
        return event;
    }

    public List<AuditEvent> recentEvents() {
        synchronized (recent) {
            return List.copyOf(recent);
        }
    }

    public void clearRecent() {
        synchronized (recent) {
            recent.clear();
        }
    }
}
