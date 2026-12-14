package com.microide.backend.catalog;

import java.util.List;

/**
 * A configurable board option (MI-040 "board options schema") — e.g. ESP32 {@code flash_size}, {@code psram}.
 * {@code values} enumerates the legal choices; {@code required} options must be present (or have a default) in
 * a configuration.
 */
public record BoardOption(String id, String label, List<OptionValue> values, String defaultValue, boolean required) {

    public BoardOption {
        values = List.copyOf(values);
    }

    public boolean allows(String value) {
        return values.stream().anyMatch(v -> v.value().equals(value));
    }
}
