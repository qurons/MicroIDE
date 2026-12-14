package com.microide.feature.catalog

/**
 * A user's in-progress configuration of a board's options (MI-042 option editor): the chosen value per option
 * id. Immutable — [select] returns a new instance — so it is trivial to test and to hold in Compose state.
 * Seeds from each option's default; validation enforces the option schema (legal value + required present).
 */
data class BoardConfig(val fqbn: String, val selections: Map<String, String> = emptyMap()) {

    companion object {
        /** Initial config: each option with a default is pre-selected; required options without a default are unset. */
        fun fromBoard(board: Board): BoardConfig =
            BoardConfig(board.fqbn, board.options.mapNotNull { o -> o.defaultValue?.let { o.id to it } }.toMap())
    }

    /** Sets [optionId] to [value] (only if the board declares that option). */
    fun select(board: Board, optionId: String, value: String): BoardConfig {
        if (board.options.none { it.id == optionId }) return this
        return copy(selections = selections + (optionId to value))
    }

    /** Validates against the board's option schema; returns [BoardConfigResult]. */
    fun validate(board: Board): BoardConfigResult {
        val errors = mutableListOf<String>()
        for (option in board.options) {
            val chosen = selections[option.id]
            if (chosen == null) {
                if (option.required) errors += "Option '${option.label}' is required"
            } else if (chosen !in option.values) {
                errors += "Value '$chosen' is not allowed for '${option.label}'"
            }
        }
        // Reject selections for options the board no longer declares (stale config).
        for (id in selections.keys) {
            if (board.options.none { it.id == id }) errors += "Unknown option '$id'"
        }
        return if (errors.isEmpty()) BoardConfigResult.Valid(this) else BoardConfigResult.Invalid(errors)
    }

    fun valueOf(optionId: String): String? = selections[optionId]
}

/** Outcome of validating a [BoardConfig] against a [Board]. */
sealed interface BoardConfigResult {
    data class Valid(val config: BoardConfig) : BoardConfigResult
    data class Invalid(val errors: List<String>) : BoardConfigResult
}
