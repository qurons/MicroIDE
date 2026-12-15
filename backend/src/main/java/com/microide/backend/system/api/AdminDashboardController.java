package com.microide.backend.system.api;

import com.microide.backend.auth.AuthFilter;
import com.microide.backend.auth.AuthPrincipal;
import com.microide.backend.auth.ForbiddenException;
import com.microide.backend.auth.Role;
import com.microide.backend.auth.UnauthorizedException;
import com.microide.backend.auth.UserAccount;
import com.microide.backend.auth.UserAccountRepository;
import com.microide.backend.build.BuildJob;
import com.microide.backend.build.BuildRepository;
import com.microide.backend.build.JdbcBuildRepository;
import com.microide.backend.catalog.BoardCatalog;
import com.microide.backend.library.LibraryCatalog;
import com.microide.backend.shared.web.ApiPaths;
import com.microide.backend.storage.ObjectStorage;
import com.microide.backend.storage.S3ObjectStorageAdapter;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin monitoring & OpenAPI endpoints powering the built-in MicroIDE Obsidian Studio Web UI.
 * {@code /api/v1/admin/overview} strictly requires an authenticated {@link Role#ADMIN} JWT.
 */
@RestController
@RequestMapping(ApiPaths.V1)
class AdminDashboardController {

    private final UserAccountRepository users;
    private final BuildRepository builds;
    private final LibraryCatalog libraries = LibraryCatalog.defaultCatalog();
    private final ObjectStorage storage;
    private final String version;
    private final boolean workerEnabled;
    private final String compilerMode;

    AdminDashboardController(
            UserAccountRepository users,
            BuildRepository builds,
            ObjectStorage storage,
            @Value("${microide.version:0.1.0-SNAPSHOT}") String version,
            @Value("${microide.worker.enabled:false}") boolean workerEnabled,
            @Value("${microide.worker.compiler:arduino-cli}") String compilerMode) {
        this.users = users;
        this.builds = builds;
        this.storage = storage;
        this.version = version;
        this.workerEnabled = workerEnabled;
        this.compilerMode = compilerMode;
    }

    @GetMapping("/admin/overview")
    AdminOverview overview(HttpServletRequest request) {
        AuthPrincipal principal = (AuthPrincipal) request.getAttribute(AuthFilter.PRINCIPAL_ATTR);
        if (principal == null) {
            throw new UnauthorizedException("authentication required");
        }
        if (!principal.roles().contains(Role.ADMIN)) {
            throw new ForbiddenException("Administrator role required.");
        }
        List<UserSummary> recentUsers = users.listRecent(50).stream()
                .map(UserSummary::from)
                .toList();
        List<BuildSummary> recentBuilds = builds.listRecent(50).stream()
                .map(BuildSummary::from)
                .toList();
        return new AdminOverview(
                version,
                workerEnabled,
                compilerMode,
                builds instanceof JdbcBuildRepository ? "PostgreSQL" : "InMemory",
                storage instanceof S3ObjectStorageAdapter ? "S3 (RustFS)" : "InMemory",
                users.count(),
                recentBuilds.size(),
                BoardCatalog.all().size(),
                libraries.all().size(),
                recentUsers,
                recentBuilds);
    }

    @GetMapping(value = "/system/openapi", produces = MediaType.TEXT_PLAIN_VALUE)
    ResponseEntity<String> openApiSpec() throws IOException {
        ClassPathResource res = new ClassPathResource("openapi/microide-v1.yaml");
        String yaml = new String(res.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(yaml);
    }

    @ExceptionHandler(UnauthorizedException.class)
    ProblemDetail handleUnauthorized(UnauthorizedException ex) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Authentication required.");
        body.setTitle("Unauthorized");
        body.setType(URI.create("urn:microide:problem:unauthorized"));
        return body;
    }

    @ExceptionHandler(ForbiddenException.class)
    ProblemDetail handleForbidden(ForbiddenException ex) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        body.setTitle("Forbidden");
        body.setType(URI.create("urn:microide:problem:forbidden"));
        return body;
    }

    record UserSummary(
            String id,
            String email,
            String username,
            String displayName,
            String roleTitle,
            String organization,
            Set<String> roles,
            Instant createdAt) {
        static UserSummary from(UserAccount u) {
            return new UserSummary(
                    u.id().toString(),
                    u.email(),
                    u.username(),
                    u.displayName(),
                    u.roleTitle(),
                    u.organization(),
                    u.roles().stream().map(Enum::name).collect(Collectors.toSet()),
                    u.createdAt());
        }
    }

    record BuildSummary(
            String id,
            String ownerId,
            String boardFqbn,
            String sourceRef,
            String status,
            Instant createdAt,
            Instant finishedAt) {
        static BuildSummary from(BuildJob b) {
            return new BuildSummary(
                    b.id(),
                    b.ownerId(),
                    b.boardFqbn(),
                    b.sourceRef(),
                    b.status().name(),
                    b.createdAt(),
                    b.finishedAt());
        }
    }

    record AdminOverview(
            String version,
            boolean workerEnabled,
            String compilerMode,
            String databaseBackend,
            String storageBackend,
            long totalUsers,
            int recentBuildCount,
            int boardCount,
            int libraryCount,
            List<UserSummary> recentUsers,
            List<BuildSummary> recentBuilds) {
    }
}
