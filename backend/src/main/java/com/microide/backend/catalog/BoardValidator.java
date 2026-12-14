package com.microide.backend.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates a {@link BoardConfiguration} against a {@link BoardDefinition}'s options schema (MI-040). Rejects
 * unknown options and values not in the enumerated set, and requires a value for required options without a
 * default (acceptance: "Invalid board configuration rad etiladi").
 */
public final class BoardValidator {

    private BoardValidator() {
    }

    public static ValidationResult validate(BoardDefinition board, BoardConfiguration config) {
        List<String> errors = new ArrayList<>();
        if (config == null || !board.fqbn().equals(config.fqbn())) {
            return new ValidationResult(false, List.of("configuration FQBN does not match board " + board.fqbn()));
        }
        Set<String> optionIds = board.options().stream().map(BoardOption::id).collect(Collectors.toSet());
        for (String key : config.options().keySet()) {
            if (!optionIds.contains(key)) {
                errors.add("unknown option '" + key + "' for " + board.fqbn());
            }
        }
        for (BoardOption option : board.options()) {
            String value = config.options().get(option.id());
            if (value == null) {
                if (option.required() && option.defaultValue() == null) {
                    errors.add("missing required option '" + option.id() + "'");
                }
            } else if (!option.allows(value)) {
                errors.add("invalid value '" + value + "' for option '" + option.id() + "'");
            }
        }
        return errors.isEmpty() ? ValidationResult.ok() : new ValidationResult(false, errors);
    }
}
