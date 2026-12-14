package com.microide.feature.catalog

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult

/**
 * Minimal project draft carrying just the board selection (MI-042). The full project domain lands with
 * MI-020; this keeps the board-selection behaviour testable now and maps directly onto the existing
 * `board_fqbn` column in the local schema (core/db).
 */
data class ProjectDraft(
    val id: String,
    val name: String,
    val boardFqbn: String? = null,
)

/**
 * Applies a board selection to a project draft, validating the chosen board exists in the catalog. A project
 * cannot be flashed or built without a known board, so an unknown FQBN is rejected rather than stored.
 */
object BoardSelection {
    fun select(draft: ProjectDraft, board: Board): ProjectDraft = draft.copy(boardFqbn = board.fqbn)

    fun select(draft: ProjectDraft, fqbn: String, catalog: List<Board>): AppResult<ProjectDraft> {
        val board = catalog.firstOrNull { it.fqbn == fqbn }
            ?: return AppResult.failure(AppError.NotFound("board", fqbn))
        return AppResult.success(select(draft, board))
    }

    fun isComplete(draft: ProjectDraft): Boolean = draft.boardFqbn != null
}
