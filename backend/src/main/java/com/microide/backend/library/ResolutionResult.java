package com.microide.backend.library;

import java.util.List;

/** Outcome of running {@link DependencyResolver} over a project's direct dependencies (MI-131). */
public sealed interface ResolutionResult
        permits ResolutionResult.Resolved, ResolutionResult.Conflict, ResolutionResult.NotFound, ResolutionResult.Cyclic {

    record Resolved(Lockfile lockfile) implements ResolutionResult {
    }

    record DependencyConflict(String libraryId, List<String> requirements, String message) {
        public DependencyConflict {
            requirements = requirements == null ? List.of() : List.copyOf(requirements);
        }
    }

    record Conflict(List<DependencyConflict> conflicts) implements ResolutionResult {
        public Conflict {
            conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
        }
    }

    record NotFound(String libraryId, String requiredBy) implements ResolutionResult {
    }

    record Cyclic(List<String> cycle) implements ResolutionResult {
        public Cyclic {
            cycle = cycle == null ? List.of() : List.copyOf(cycle);
        }
    }
}
