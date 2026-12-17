package com.microide.backend.build.api;

import com.microide.backend.audit.AuditEvent;
import com.microide.backend.audit.AuditLogger;
import com.microide.backend.auth.AuthFilter;
import com.microide.backend.auth.AuthPrincipal;
import com.microide.backend.auth.UnauthorizedException;
import com.microide.backend.build.BuildJob;
import com.microide.backend.build.BuildLog;
import com.microide.backend.build.BuildService;
import com.microide.backend.build.CreateBuildRequest;
import com.microide.backend.build.stream.BuildLogStreamer;
import com.microide.backend.build.worker.BuildJobSpec;
import com.microide.backend.queue.JobQueue;
import com.microide.backend.shared.web.ApiPaths;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Build REST API (MI-114 / MI-115 / MI-103): create / get status / cancel / logs / SSE stream / artifact
 * metadata & binary download under {@code /api/v1/builds}.
 *
 * <p>Authenticated via the MI-103 {@link AuthFilter} bearer token ({@link AuthPrincipal}); every read, cancel,
 * log and artifact endpoint is ownership-checked (a foreign build returns 404, not 403, so existence is not
 * leaked). Idempotency uses the {@code Idempotency-Key} header.
 */
@RestController
@RequestMapping(ApiPaths.V1 + "/builds")
class BuildController {

    static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    static final String CHECKSUM_HEADER = "X-Checksum-Sha256";

    private final BuildService service;
    private final BuildLogStreamer streamer;
    private final AuditLogger audit;
    private final JobQueue queue;

    BuildController(BuildService service, BuildLogStreamer streamer, AuditLogger audit) {
        this(service, streamer, audit, null);
    }

    @Autowired
    BuildController(BuildService service, BuildLogStreamer streamer, AuditLogger audit, JobQueue queue) {
        this.service = service;
        this.streamer = streamer;
        this.audit = audit;
        this.queue = queue;
    }

    @PostMapping(value = "/sources", consumes = {MediaType.APPLICATION_OCTET_STREAM_VALUE, "application/zip"})
    ResponseEntity<BuildService.SourceSnapshotDto> uploadSource(
            @RequestBody byte[] zipBytes,
            HttpServletRequest httpRequest) {
        String userId = principal(httpRequest).userId();
        BuildService.SourceSnapshotDto snapshot = service.uploadSource(userId, zipBytes);
        audit.record(userId, "build.source.upload", "source", snapshot.sourceRef(), AuditEvent.AuditOutcome.SUCCESS);
        return ResponseEntity.status(HttpStatus.CREATED).body(snapshot);
    }

    @PostMapping
    ResponseEntity<BuildJob> create(
            @RequestBody CreateBuildRequest request,
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            HttpServletRequest httpRequest) {
        String userId = principal(httpRequest).userId();
        BuildJob job = service.create(userId, idempotencyKey, request);
        if (queue != null && queue.find(job.id()).isEmpty()) {
            BuildJobSpec spec = new BuildJobSpec(userId, job.boardFqbn(), job.sourceRef(), job.correlationId());
            queue.enqueue(job.id(), "build", spec.encode(), 3, Instant.now());
        }
        audit.record(userId, "build.create", "build", job.id(), AuditEvent.AuditOutcome.SUCCESS);
        return ResponseEntity.status(HttpStatus.CREATED).body(job);
    }

    @GetMapping
    List<BuildJob> listMine(HttpServletRequest httpRequest) {
        return service.listForOwner(principal(httpRequest).userId(), 50);
    }

    @GetMapping("/{id}")
    BuildJob get(@PathVariable String id, HttpServletRequest httpRequest) {
        return service.get(principal(httpRequest).userId(), id);
    }

    @PostMapping("/{id}/cancel")
    BuildJob cancel(@PathVariable String id, HttpServletRequest httpRequest) {
        String userId = principal(httpRequest).userId();
        BuildJob cancelled = service.cancel(userId, id);
        if (queue != null) {
            queue.cancel(id, Instant.now());
        }
        audit.record(userId, "build.cancel", "build", id, AuditEvent.AuditOutcome.SUCCESS);
        return cancelled;
    }

    @GetMapping("/{id}/logs")
    List<BuildLog> logs(@PathVariable String id, HttpServletRequest httpRequest) {
        return service.logs(principal(httpRequest).userId(), id);
    }

    @GetMapping("/{id}/artifact")
    ArtifactDto artifact(@PathVariable String id, HttpServletRequest httpRequest) {
        return service.artifact(principal(httpRequest).userId(), id);
    }

    @GetMapping("/{id}/artifact/download")
    ResponseEntity<byte[]> downloadArtifact(@PathVariable String id, HttpServletRequest httpRequest) {
        String userId = principal(httpRequest).userId();
        BuildService.ArtifactContent content = service.downloadArtifact(userId, id);
        audit.record(userId, "build.artifact.download", "build", id, AuditEvent.AuditOutcome.SUCCESS);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(CHECKSUM_HEADER, content.sha256())
                .body(content.bytes());
    }

    /**
     * SSE build-log stream (MI-115). Ownership-checked; replays events after the client's {@code Last-Event-ID}
     * so a reconnect resumes without gaps, and each event carries its monotonic sequence id for de-duplication.
     */
    @GetMapping(value = "/{id}/logs/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter streamLogs(
            @PathVariable String id,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId,
            HttpServletRequest httpRequest) {
        service.get(principal(httpRequest).userId(), id); // 404 if not the owner
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        try {
            for (BuildLogStreamer.StreamEvent event : streamer.replay(id, lastEventId)) {
                emitter.send(SseEmitter.event().id(Long.toString(event.id())).data(event.data()));
            }
            emitter.complete();
        } catch (java.io.IOException e) {
            emitter.completeWithError(e);
        }
        return emitter;
    }

    private AuthPrincipal principal(HttpServletRequest request) {
        AuthPrincipal principal = (AuthPrincipal) request.getAttribute(AuthFilter.PRINCIPAL_ATTR);
        if (principal == null) {
            throw new UnauthorizedException("authentication required");
        }
        return principal;
    }

    private static final long SSE_TIMEOUT_MS = 30_000L;
}
