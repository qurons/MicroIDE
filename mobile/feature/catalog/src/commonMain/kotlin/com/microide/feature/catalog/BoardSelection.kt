package com.microide.feature.catalog

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult

/**
 * Minimal project draft carrying the board selection and its validated option values (MI-042 / MI-042oe).
 * The full project domain lands with MI-020; this keeps board+option selection testable now and maps
 * directly onto the existing `board_fqbn` column in the local schema (core/db).
 */
data class ProjectDraft(
    val id: String,
    val name: String,
    val boardFqbn: String? = null,
    val boardOptions: Map<String, String> = emptyMap(),
) {
    /** Reconstructs the [BoardConfig] for this draft, or null when no board is selected yet. */
    val boardConfig: BoardConfig?
        get() = boardFqbn?.let { BoardConfig(it, boardOptions) }
}

/**
 * Applies a board selection (and optionally a configured [BoardConfig]) to a project draft, validating the
 * chosen board exists in the catalog and its options satisfy the board's option schema. A project cannot be
 * flashed or built without a known board and valid options, so invalid selections are rejected.
 */
object BoardSelection {
    fun select(draft: ProjectDraft, board: Board): ProjectDraft =
        draft.copy(
            boardFqbn = board.fqbn,
            boardOptions = BoardConfig.fromBoard(board).selections,
        )

    fun select(draft: ProjectDraft, fqbn: String, catalog: List<Board>): AppResult<ProjectDraft> {
        val board = catalog.firstOrNull { it.fqbn == fqbn }
            ?: return AppResult.failure(AppError.NotFound("board", fqbn))
        return AppResult.success(select(draft, board))
    }

    /** Attaches a validated [BoardConfig] (board + chosen options) to [draft]. */
    fun select(draft: ProjectDraft, config: BoardConfig, board: Board): AppResult<ProjectDraft> {
        if (config.fqbn != board.fqbn) {
            return AppResult.failure(
                AppError.Validation("boardFqbn", "fqbn_mismatch", "expected ${board.fqbn}, got ${config.fqbn}"),
            )
        }
        return when (val result = config.validate(board)) {
            is BoardConfigResult.Valid -> AppResult.success(
                draft.copy(boardFqbn = board.fqbn, boardOptions = result.config.selections),
            )
            is BoardConfigResult.Invalid -> AppResult.failure(
                AppError.Validation("boardOptions", "invalid_board_options", result.errors.joinToString("; ")),
            )
        }
    }

    /** Looks up [config.fqbn] in [catalog] and attaches the validated [config] to [draft]. */
    fun select(draft: ProjectDraft, config: BoardConfig, catalog: List<Board>): AppResult<ProjectDraft> {
        val board = catalog.firstOrNull { it.fqbn == config.fqbn }
            ?: return AppResult.failure(AppError.NotFound("board", config.fqbn))
        return select(draft, config, board)
    }

    fun isComplete(draft: ProjectDraft): Boolean = draft.boardFqbn != null
}
