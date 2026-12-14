package com.microide.backend.build.api;

import com.microide.backend.build.BuildJob;
import com.microide.backend.build.BuildLog;
import com.microide.backend.build.BuildService;
import com.microide.backend.build.CreateBuildRequest;
import com.microide.backend.shared.web.ApiPaths;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Build REST API (MI-114): create / get status / cancel / logs / artifact metadata under {@code /api/v1/builds}.
 *
 * <p>Identity is read from the {@code X-Microide-User} header as a placeholder until authentication (MI-103)
 * supplies a real principal; every read/cancel/artifact is ownership-checked (a foreign build returns 404, not
 * 403, so existence is not leaked). Idempotency uses the {@code Idempotency-Key} header.
 */
@RestController
@RequestMapping(ApiPaths.V1 + "/builds")
class BuildController {

    static final String USER_HEADER = "X-Microide-User";
    static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private final BuildService service;

    BuildController(BuildService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<BuildJob> create(
            @RequestBody CreateBuildRequest request,
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @RequestHeader(value = USER_HEADER, defaultValue = "anonymous") String user) {
        BuildJob job = service.create(user, idempotencyKey, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(job);
    }

    @GetMapping("/{id}")
    BuildJob get(
            @PathVariable String id,
            @RequestHeader(value = USER_HEADER, defaultValue = "anonymous") String user) {
        return service.get(user, id);
    }

    @PostMapping("/{id}/cancel")
    BuildJob cancel(
            @PathVariable String id,
            @RequestHeader(value = USER_HEADER, defaultValue = "anonymous") String user) {
        return service.cancel(user, id);
    }

    @GetMapping("/{id}/logs")
    List<BuildLog> logs(
            @PathVariable String id,
            @RequestHeader(value = USER_HEADER, defaultValue = "anonymous") String user) {
        return service.logs(user, id);
    }

    @GetMapping("/{id}/artifact")
    ArtifactDto artifact(
            @PathVariable String id,
            @RequestHeader(value = USER_HEADER, defaultValue = "anonymous") String user) {
        return service.artifact(user, id);
    }
}
