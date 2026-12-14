package com.microide.backend.catalog;

import java.util.Map;

/** A chosen board configuration for a build (MI-040): the FQBN plus selected option values. */
public record BoardConfiguration(String fqbn, Map<String, String> options) {

    public BoardConfiguration {
        options = Map.copyOf(options);
    }
}
