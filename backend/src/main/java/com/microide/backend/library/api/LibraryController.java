package com.microide.backend.library.api;

import com.microide.backend.catalog.api.PagedResponse;
import com.microide.backend.library.DependencyResolver;
import com.microide.backend.library.LibraryCatalog;
import com.microide.backend.library.LibraryDefinition;
import com.microide.backend.library.LibraryDependency;
import com.microide.backend.library.LibraryRelease;
import com.microide.backend.library.ResolutionResult;
import com.microide.backend.shared.web.ApiPaths;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Library catalog & dependency resolution REST API (MI-130, MI-131) under {@code /api/v1/libraries}.
 * Public read catalog (version, license, source, untrusted flag) + deterministic lockfile resolution endpoint.
 */
@RestController
@RequestMapping(ApiPaths.V1 + "/libraries")
class LibraryController {

    record ResolveRequest(List<LibraryDependency> dependencies) {
    }

    private final LibraryCatalog catalog = LibraryCatalog.defaultCatalog();
    private final DependencyResolver resolver = new DependencyResolver(catalog);

    @GetMapping
    PagedResponse<LibraryDefinition> list(
            @RequestParam(name = "q", defaultValue = "") String query,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be >=0 and size in 1..100");
        }
        List<LibraryDefinition> filtered = catalog.search(query);
        long total = filtered.size();
        int from = (int) Math.min((long) page * size, total);
        int to = (int) Math.min(from + (long) size, total);
        int totalPages = (int) Math.ceil(total / (double) size);
        return new PagedResponse<>(filtered.subList(from, to), page, size, total, totalPages);
    }

    @GetMapping("/{id}")
    LibraryDefinition detail(@PathVariable String id) {
        return catalog.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "library not found"));
    }

    @GetMapping("/{id}/versions")
    List<LibraryRelease> versions(@PathVariable String id) {
        return detail(id).releases();
    }

    @PostMapping("/resolve")
    ResponseEntity<?> resolve(@RequestBody ResolveRequest request) {
        List<LibraryDependency> deps = request == null || request.dependencies() == null
                ? List.of()
                : request.dependencies();
        ResolutionResult result;
        try {
            result = resolver.resolve(deps);
        } catch (IllegalArgumentException e) {
            ProblemDetail bad = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
            bad.setTitle("Bad Request");
            bad.setType(URI.create("urn:microide:problem:library.invalid_constraint"));
            return ResponseEntity.badRequest().body(bad);
        }
        return switch (result) {
            case ResolutionResult.Resolved resolved -> ResponseEntity.ok(resolved.lockfile());
            case ResolutionResult.Conflict conflict -> {
                String summary = conflict.conflicts().stream()
                        .map(ResolutionResult.DependencyConflict::message)
                        .reduce((a, b) -> a + "; " + b)
                        .orElse("Dependency version conflict");
                ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, summary);
                problem.setTitle("Dependency Conflict");
                problem.setType(URI.create("urn:microide:problem:library.conflict"));
                problem.setProperty("conflicts", conflict.conflicts());
                yield ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
            }
            case ResolutionResult.Cyclic cyclic -> {
                ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                        HttpStatus.CONFLICT, "Cyclic dependency detected: " + String.join(" -> ", cyclic.cycle()));
                problem.setTitle("Cyclic Dependency");
                problem.setType(URI.create("urn:microide:problem:library.cycle"));
                problem.setProperty("cycle", cyclic.cycle());
                yield ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
            }
            case ResolutionResult.NotFound notFound -> {
                ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                        HttpStatus.NOT_FOUND,
                        "Library '" + notFound.libraryId() + "' required by " + notFound.requiredBy() + " was not found");
                problem.setTitle("Library Not Found");
                problem.setType(URI.create("urn:microide:problem:library.not_found"));
                yield ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
            }
        };
    }
}
