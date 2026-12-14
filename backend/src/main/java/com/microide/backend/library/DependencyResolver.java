package com.microide.backend.library;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Deterministic SemVer dependency resolver (MI-131).
 *
 * <p>Resolves direct + transitive dependencies from a {@link LibraryCatalog}, detects cycles and version
 * conflicts with human-readable diagnostics naming every requester and constraint, and emits a canonically
 * ordered {@link Lockfile}. Input order never changes the resolved graph or lockfile digest.
 */
public final class DependencyResolver {

    private record Requirement(String requiredBy, VersionConstraint constraint) {
    }

    private final LibraryCatalog catalog;

    public DependencyResolver(LibraryCatalog catalog) {
        this.catalog = catalog;
    }

    public ResolutionResult resolve(List<LibraryDependency> directDependencies) {
        if (directDependencies == null || directDependencies.isEmpty()) {
            return new ResolutionResult.Resolved(Lockfile.fromPackages(List.of()));
        }

        // Canonicalize & sort direct inputs so resolution is independent of caller order.
        List<LibraryDependency> sortedDirect = directDependencies.stream()
                .map(d -> new LibraryDependency(normalizeId(d.libraryId()), d.constraint().trim()))
                .sorted(Comparator.comparing(LibraryDependency::libraryId).thenComparing(LibraryDependency::constraint))
                .toList();

        // Parse all root constraints upfront (surfaces malformed syntax cleanly via IllegalArgumentException).
        Map<String, List<Requirement>> constraints = new TreeMap<>();
        for (LibraryDependency dep : sortedDirect) {
            VersionConstraint parsed = VersionConstraint.parse(dep.constraint());
            constraints.computeIfAbsent(dep.libraryId(), k -> new ArrayList<>())
                    .add(new Requirement("root", parsed));
        }

        // Iteratively expand transitive dependencies and tighten constraints until fixed point.
        Map<String, LibraryRelease> selected = new TreeMap<>();
        Deque<String> queue = new ArrayDeque<>(constraints.keySet());
        Map<String, Set<String>> edges = new LinkedHashMap<>();

        while (!queue.isEmpty()) {
            String libId = queue.removeFirst();
            List<Requirement> reqs = constraints.get(libId);
            Optional<LibraryDefinition> maybeDef = catalog.findById(libId);
            if (maybeDef.isEmpty()) {
                return new ResolutionResult.NotFound(libId, reqs.getFirst().requiredBy());
            }
            LibraryDefinition def = maybeDef.get();
            Optional<LibraryRelease> best = pickHighestMatching(def, reqs);
            if (best.isEmpty()) {
                return conflictFor(libId, reqs, def);
            }
            LibraryRelease chosen = best.get();
            LibraryRelease previous = selected.put(libId, chosen);
            if (previous != null && previous.version().equals(chosen.version())) {
                continue;
            }

            Set<String> children = new LinkedHashSet<>();
            List<LibraryDependency> sortedTransitive = chosen.dependencies().stream()
                    .map(d -> new LibraryDependency(normalizeId(d.libraryId()), d.constraint().trim()))
                    .sorted(Comparator.comparing(LibraryDependency::libraryId))
                    .toList();

            for (LibraryDependency trans : sortedTransitive) {
                children.add(trans.libraryId());
                VersionConstraint parsed = VersionConstraint.parse(trans.constraint());
                String requester = libId + "@" + chosen.version();
                List<Requirement> targetReqs = constraints.computeIfAbsent(trans.libraryId(), k -> new ArrayList<>());
                boolean alreadyRecorded = targetReqs.stream()
                        .anyMatch(r -> r.requiredBy().equals(requester) && r.constraint().raw().equals(parsed.raw()));
                if (!alreadyRecorded) {
                    targetReqs.add(new Requirement(requester, parsed));
                }
                queue.addLast(trans.libraryId());
            }
            edges.put(libId, children);

            // Detect cycles immediately once edges are updated.
            Optional<List<String>> cycle = findCycle(edges);
            if (cycle.isPresent()) {
                return new ResolutionResult.Cyclic(cycle.get());
            }
        }

        // Final verification pass: ensure every selected release still satisfies all constraints.
        List<ResolutionResult.DependencyConflict> conflicts = new ArrayList<>();
        for (Map.Entry<String, List<Requirement>> entry : constraints.entrySet()) {
            String libId = entry.getKey();
            LibraryDefinition def = catalog.findById(libId).orElseThrow();
            LibraryRelease chosen = selected.get(libId);
            SemVer chosenVer = SemVer.parse(chosen.version());
            boolean valid = entry.getValue().stream().allMatch(r -> r.constraint().matches(chosenVer));
            if (!valid) {
                conflicts.add(buildConflict(libId, entry.getValue(), def));
            }
        }
        if (!conflicts.isEmpty()) {
            return new ResolutionResult.Conflict(conflicts);
        }

        List<Lockfile.LockedLibrary> locked = new ArrayList<>(selected.size());
        for (Map.Entry<String, LibraryRelease> entry : selected.entrySet()) {
            String libId = entry.getKey();
            LibraryRelease rel = entry.getValue();
            LibraryDefinition def = catalog.findById(libId).orElseThrow();
            List<String> requesters = constraints.get(libId).stream()
                    .map(Requirement::requiredBy)
                    .distinct()
                    .sorted()
                    .toList();
            locked.add(new Lockfile.LockedLibrary(
                    libId,
                    rel.version(),
                    rel.sha256(),
                    def.source().name(),
                    def.untrusted(),
                    requesters));
        }
        return new ResolutionResult.Resolved(Lockfile.fromPackages(locked));
    }

    private static Optional<LibraryRelease> pickHighestMatching(LibraryDefinition def, List<Requirement> reqs) {
        return def.releases().stream()
                .filter(rel -> {
                    SemVer v = SemVer.parse(rel.version());
                    return reqs.stream().allMatch(r -> r.constraint().matches(v));
                })
                .max(Comparator.comparing(rel -> SemVer.parse(rel.version())));
    }

    private static ResolutionResult.Conflict conflictFor(String libId, List<Requirement> reqs, LibraryDefinition def) {
        return new ResolutionResult.Conflict(List.of(buildConflict(libId, reqs, def)));
    }

    private static ResolutionResult.DependencyConflict buildConflict(
            String libId, List<Requirement> reqs, LibraryDefinition def) {
        List<String> descriptions = reqs.stream()
                .map(r -> r.requiredBy() + " requires " + r.constraint().raw())
                .sorted()
                .toList();
        List<String> available = def.releases().stream().map(LibraryRelease::version).toList();
        String msg = "No version of '" + libId + "' satisfies all constraints ("
                + String.join("; ", descriptions) + "); available: " + available;
        return new ResolutionResult.DependencyConflict(libId, descriptions, msg);
    }

    private static Optional<List<String>> findCycle(Map<String, Set<String>> edges) {
        Set<String> visited = new LinkedHashSet<>();
        List<String> path = new ArrayList<>();
        Set<String> onPath = new LinkedHashSet<>();
        for (String node : edges.keySet()) {
            if (!visited.contains(node)) {
                Optional<List<String>> found = dfsCycle(node, edges, visited, path, onPath);
                if (found.isPresent()) {
                    return found;
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<List<String>> dfsCycle(
            String node,
            Map<String, Set<String>> edges,
            Set<String> visited,
            List<String> path,
            Set<String> onPath) {
        visited.add(node);
        onPath.add(node);
        path.add(node);
        for (String next : edges.getOrDefault(node, Set.of())) {
            if (onPath.contains(next)) {
                int idx = path.indexOf(next);
                List<String> cycle = new ArrayList<>(path.subList(idx, path.size()));
                cycle.add(next);
                return Optional.of(List.copyOf(cycle));
            }
            if (!visited.contains(next)) {
                Optional<List<String>> found = dfsCycle(next, edges, visited, path, onPath);
                if (found.isPresent()) {
                    return found;
                }
            }
        }
        path.removeLast();
        onPath.remove(node);
        return Optional.empty();
    }

    private static String normalizeId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("libraryId is required");
        }
        return raw.trim().toLowerCase(Locale.ROOT);
    }
}
