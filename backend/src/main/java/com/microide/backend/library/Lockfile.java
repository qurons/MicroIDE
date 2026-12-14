package com.microide.backend.library;

import com.microide.backend.storage.Checksums;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Deterministic dependency lockfile (MI-131). Packages are canonically ordered by {@code libraryId} and
 * hashed into {@code contentSha256}, so the same lockfile always identifies and reproduces the exact same
 * pinned dependency set.
 */
public record Lockfile(int schemaVersion, List<LockedLibrary> packages, String contentSha256) {

    public static final int CURRENT_SCHEMA_VERSION = 1;

    public Lockfile {
        packages = packages == null ? List.of() : List.copyOf(packages);
    }

    public record LockedLibrary(
            String libraryId,
            String version,
            String sha256,
            String sourceName,
            boolean untrusted,
            List<String> requiredBy
    ) {
        public LockedLibrary {
            requiredBy = requiredBy == null ? List.of() : List.copyOf(requiredBy);
        }
    }

    public static Lockfile fromPackages(List<LockedLibrary> unsorted) {
        List<LockedLibrary> sorted = unsorted.stream()
                .sorted(Comparator.comparing(LockedLibrary::libraryId))
                .toList();
        StringBuilder canonical = new StringBuilder();
        canonical.append("schema=").append(CURRENT_SCHEMA_VERSION).append('\n');
        for (LockedLibrary pkg : sorted) {
            canonical.append(pkg.libraryId())
                    .append('@').append(pkg.version())
                    .append('#').append(pkg.sha256())
                    .append('\n');
        }
        String digest = Checksums.sha256Hex(canonical.toString().getBytes(StandardCharsets.UTF_8));
        return new Lockfile(CURRENT_SCHEMA_VERSION, sorted, digest);
    }

    /**
     * Re-materializes the pinned releases from {@code catalog} and verifies every pinned checksum matches,
     * guaranteeing the same lockfile always yields the exact same dependency set.
     */
    public List<LibraryRelease> materialize(LibraryCatalog catalog) {
        List<LibraryRelease> out = new java.util.ArrayList<>(packages.size());
        for (LockedLibrary pkg : packages) {
            LibraryDefinition def = catalog.findById(pkg.libraryId())
                    .orElseThrow(() -> new IllegalStateException("locked library missing from catalog: " + pkg.libraryId()));
            Optional<LibraryRelease> rel = def.releases().stream()
                    .filter(r -> r.version().equals(pkg.version()))
                    .findFirst();
            LibraryRelease found = rel.orElseThrow(() ->
                    new IllegalStateException("locked version missing: " + pkg.libraryId() + "@" + pkg.version()));
            if (!found.sha256().equals(pkg.sha256())) {
                throw new IllegalStateException("checksum mismatch for " + pkg.libraryId() + "@" + pkg.version());
            }
            out.add(found);
        }
        return List.copyOf(out);
    }
}
