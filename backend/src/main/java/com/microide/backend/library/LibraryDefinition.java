package com.microide.backend.library;

import java.util.List;

/**
 * Normalized library catalog entry (MI-130). Always exposes {@code latestVersion}, {@code license},
 * {@code source}, and the explicit {@code untrusted} flag so clients clearly warn before installing
 * third-party/community sources.
 */
public record LibraryDefinition(
        String id,
        String name,
        String author,
        String summary,
        String license,
        LibrarySource source,
        boolean untrusted,
        String latestVersion,
        List<String> architectures,
        List<LibraryRelease> releases
) {
    public LibraryDefinition {
        architectures = architectures == null ? List.of("*") : List.copyOf(architectures);
        releases = releases == null ? List.of() : List.copyOf(releases);
    }
}
