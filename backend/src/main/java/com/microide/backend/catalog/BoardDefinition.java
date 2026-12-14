package com.microide.backend.catalog;

import java.util.List;
import java.util.Set;

/**
 * A board's full definition (MI-040): FQBN, owning {@link PlatformPackage} + pinned version, the options
 * schema, and upload metadata (protocol, baud, flash address). {@code metadataVersion} makes the catalog
 * entry itself versioned (acceptance: "Board metadata versioned").
 */
public record BoardDefinition(
        String fqbn,
        String name,
        String packageId,
        String packageVersion,
        List<BoardOption> options,
        UploadProtocol uploadProtocol,
        int uploadBaud,
        long flashAddress,
        Set<String> features,
        int metadataVersion
) {

    public BoardDefinition {
        options = List.copyOf(options);
        features = Set.copyOf(features);
    }

    public BoardOption option(String id) {
        return options.stream().filter(o -> o.id().equals(id)).findFirst().orElse(null);
    }
}
