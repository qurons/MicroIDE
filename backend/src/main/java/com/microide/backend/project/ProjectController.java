package com.microide.backend.project;

import com.microide.backend.auth.AuthFilter;
import com.microide.backend.auth.AuthPrincipal;
import com.microide.backend.auth.UnauthorizedException;
import com.microide.backend.shared.web.ApiPaths;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Project CRUD + source upload/download REST API (MI-140). Registered conditionally (not in the default
 * datasource-less test profile) so existing web tests are unaffected; when {@code microide.projects.enabled=true}
 * and a datasource is present it is scanned and mapped as a normal REST controller.
 */
@RestController
@ConditionalOnProperty(name = "microide.projects.enabled", havingValue = "true")
@RequestMapping(ApiPaths.V1 + "/projects")
public class ProjectController {

    record CreateProjectRequest(String name, String boardFqbn) {
    }

    record RestoreVersionRequest(String name) {
    }

    private final ProjectService service;

    ProjectController(ProjectService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<Project> create(@RequestBody CreateProjectRequest request, HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(principal(httpRequest), request.name(), request.boardFqbn()));
    }

    @GetMapping
    List<Project> list(HttpServletRequest httpRequest) {
        return service.list(principal(httpRequest));
    }

    @GetMapping("/{id}")
    Project get(@PathVariable UUID id, HttpServletRequest httpRequest) {
        return service.get(principal(httpRequest), id);
    }

    @PutMapping("/{id}")
    Project update(@PathVariable UUID id, @RequestBody CreateProjectRequest request, HttpServletRequest httpRequest) {
        return service.update(principal(httpRequest), id, request.name(), request.boardFqbn());
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable UUID id, HttpServletRequest httpRequest) {
        service.delete(principal(httpRequest), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/source")
    Project uploadSource(@PathVariable UUID id, @RequestBody byte[] content,
            @RequestHeader(value = "X-Checksum-Sha256", required = false) String sha256, HttpServletRequest httpRequest) {
        return service.uploadSource(principal(httpRequest), id, content, sha256);
    }

    @GetMapping("/{id}/source")
    ResponseEntity<byte[]> downloadSource(@PathVariable UUID id, HttpServletRequest httpRequest) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(service.downloadSource(principal(httpRequest), id));
    }

    @GetMapping("/{id}/versions")
    List<ProjectSnapshotRecord> listVersions(@PathVariable UUID id, HttpServletRequest httpRequest) {
        return service.listVersions(principal(httpRequest), id);
    }

    @PostMapping("/{id}/versions/{version}/restore")
    ResponseEntity<Project> restoreVersionAsCopy(
            @PathVariable UUID id,
            @PathVariable long version,
            @RequestBody(required = false) RestoreVersionRequest request,
            HttpServletRequest httpRequest) {
        String name = request == null ? null : request.name();
        Project copy = service.restoreVersionAsCopy(principal(httpRequest), id, version, name);
        return ResponseEntity.status(HttpStatus.CREATED).body(copy);
    }

    private AuthPrincipal principal(HttpServletRequest request) {
        AuthPrincipal principal = (AuthPrincipal) request.getAttribute(AuthFilter.PRINCIPAL_ATTR);
        if (principal == null) {
            throw new UnauthorizedException("authentication required");
        }
        return principal;
    }
}
