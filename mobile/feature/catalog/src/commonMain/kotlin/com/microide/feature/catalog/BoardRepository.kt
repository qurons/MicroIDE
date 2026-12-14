package com.microide.feature.catalog

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.NetworkKind

/** Where a catalog result came from — the UI shows an "offline / cached" badge for [CACHE]. */
enum class CatalogSource { NETWORK, CACHE }

/** A board list plus its provenance (fresh from the server vs. a cached snapshot). */
data class CatalogOutcome(val boards: List<Board>, val source: CatalogSource)

/**
 * Combines the network [BoardApi] with the [BoardCache] fallback (MI-042). On success the snapshot is cached
 * and returned as [CatalogSource.NETWORK]; if the server is unreachable the last cached boards are served as
 * [CatalogSource.CACHE]; with an empty cache the failure is surfaced. This is the offline-resilience rule the
 * board browser must satisfy.
 */
class BoardRepository(
    private val api: BoardApi,
    private val cache: BoardCache,
) {
    suspend fun load(query: String = "", page: Int = 0, size: Int = 50): AppResult<CatalogOutcome> =
        try {
            val fresh = api.list(query, page, size).items
            if (query.isBlank() && page == 0) cache.saveAll(fresh)
            AppResult.success(CatalogOutcome(fresh, CatalogSource.NETWORK))
        } catch (e: CatalogUnavailableException) {
            val cached = filter(cache.loadAll(), query)
            if (cached.isEmpty()) {
                AppResult.failure(AppError.Network(NetworkKind.OFFLINE, cause = e))
            } else {
                AppResult.success(CatalogOutcome(cached, CatalogSource.CACHE))
            }
        }

    suspend fun detail(fqbn: String): AppResult<Board> =
        try {
            AppResult.success(api.detail(fqbn))
        } catch (e: CatalogUnavailableException) {
            cache.loadAll().firstOrNull { it.fqbn == fqbn }
                ?.let { AppResult.success(it) }
                ?: AppResult.failure(AppError.NotFound("board", fqbn))
        }

    suspend fun packages(fqbn: String): List<PackageVersion> =
        try {
            api.packages(fqbn)
        } catch (e: CatalogUnavailableException) {
            emptyList()
        }

    private fun filter(boards: List<Board>, query: String): List<Board> {
        val needle = query.lowercase()
        return if (query.isBlank()) boards
        else boards.filter { it.fqbn.lowercase().contains(needle) || it.name.lowercase().contains(needle) }
    }
}
