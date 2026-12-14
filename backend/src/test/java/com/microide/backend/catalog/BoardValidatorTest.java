package com.microide.backend.catalog;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class BoardValidatorTest {

    private final BoardDefinition esp = BoardCatalog.findByFqbn("esp32:esp32:esp32s3").orElseThrow();

    @Test
    void validConfigurationPasses() {
        ValidationResult result = BoardValidator.validate(esp,
                new BoardConfiguration("esp32:esp32:esp32s3", Map.of("FlashSize", "qio", "PSRAM", "enabled")));
        assertTrue(result.valid(), () -> result.errors().toString());
    }

    @Test
    void invalidValueRejected() {
        ValidationResult result = BoardValidator.validate(esp,
                new BoardConfiguration("esp32:esp32:esp32s3", Map.of("FlashSize", "99MB", "PSRAM", "enabled")));
        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("invalid value")));
    }

    @Test
    void unknownOptionRejected() {
        ValidationResult result = BoardValidator.validate(esp,
                new BoardConfiguration("esp32:esp32:esp32s3", Map.of("FlashSize", "qio", "PSRAM", "enabled", "bogus", "x")));
        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("unknown option")));
    }

    @Test
    void missingRequiredOptionRejected() {
        ValidationResult result = BoardValidator.validate(esp,
                new BoardConfiguration("esp32:esp32:esp32s3", Map.of("FlashSize", "qio")));
        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("missing required option 'PSRAM'")));
    }

    @Test
    void fqbnMismatchRejected() {
        ValidationResult result = BoardValidator.validate(esp,
                new BoardConfiguration("arduino:avr:uno", Map.of()));
        assertFalse(result.valid());
    }
}
