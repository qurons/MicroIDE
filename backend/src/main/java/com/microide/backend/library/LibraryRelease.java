package com.microide.backend.library;

import java.util.List;

/** One published version of a library with integrity checksum and transitive dependencies (MI-130 / MI-131). */
public record LibraryRelease(String version, String sha256, List<LibraryDependency> dependencies) {

    public LibraryRelease {
        SemVer.parse(version); // enforce valid SemVer at construction
        dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
    }
}
