package com.microide.feature.catalog.boards

import com.microide.feature.catalog.Board
import com.microide.feature.catalog.BoardApi
import com.microide.feature.catalog.BoardPage
import com.microide.feature.catalog.CatalogUnavailableException
import com.microide.feature.catalog.PackageVersion
import kotlin.math.ceil

/**
 * Board catalog that always works offline: the built-in [BoardDefinitions] are the base list, and boards
 * from the optional [remote] backend catalog are merged in when it is reachable (remote entries win on equal
 * FQBN, so server-side option updates still apply). The on-device compiler only builds the built-in boards.
 */
class OfflineFirstBoardApi(
    private val remote: BoardApi? = null,
    private val builtIn: List<Board> = BoardDefinitions.catalogBoards(),
) : BoardApi {

    override suspend fun list(query: String, page: Int, size: Int): BoardPage {
        val remoteBoards = remote?.let { api ->
            try {
                api.list("", 0, REMOTE_PAGE).items
            } catch (_: CatalogUnavailableException) {
                null
            } catch (_: Exception) {
                null
            }
        }.orEmpty()
        val merged = (builtIn.associateBy { it.fqbn } + remoteBoards.associateBy { it.fqbn }).values.toList()
        val needle = query.trim().lowercase()
        val filtered = if (needle.isEmpty()) merged
        else merged.filter { it.fqbn.lowercase().contains(needle) || it.name.lowercase().contains(needle) }
        val from = (page * size).coerceIn(0, filtered.size)
        val to = (from + size).coerceAtMost(filtered.size)
        return BoardPage(
            items = filtered.subList(from, to),
            page = page,
            size = size,
            totalElements = filtered.size.toLong(),
            totalPages = if (size <= 0) 0 else ceil(filtered.size / size.toDouble()).toInt(),
        )
    }

    override suspend fun detail(fqbn: String): Board {
        val fromRemote = remote?.let { api -> runCatching { api.detail(fqbn) }.getOrNull() }
        return fromRemote ?: builtIn.firstOrNull { it.fqbn == fqbn }
            ?: throw CatalogUnavailableException("no such board: $fqbn")
    }

    override suspend fun packages(fqbn: String): List<PackageVersion> {
        val fromRemote = remote?.let { api -> runCatching { api.packages(fqbn) }.getOrNull() }
        if (!fromRemote.isNullOrEmpty()) return fromRemote
        val board = builtIn.firstOrNull { it.fqbn == fqbn } ?: return emptyList()
        return listOf(PackageVersion(board.packageId, board.packageId, board.packageVersion))
    }

    private companion object {
        const val REMOTE_PAGE = 200
    }
}
