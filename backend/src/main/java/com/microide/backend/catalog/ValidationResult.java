package com.microide.backend.catalog;

import java.util.List;

/** Result of validating a board configuration (MI-040). */
public record ValidationResult(boolean valid, List<String> errors) {

    public ValidationResult {
        errors = List.copyOf(errors);
    }

    static ValidationResult ok() {
        return new ValidationResult(true, List.of());
    }
}
