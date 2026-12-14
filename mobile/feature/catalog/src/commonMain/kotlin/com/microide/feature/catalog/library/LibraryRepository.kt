package com.microide.feature.catalog.library

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.NetworkKind
import com.microide.feature.catalog.CatalogSource

/** Offline cache port for the library catalog (MI-132). */
interface LibraryCache {
    fun readAll(): List<LibraryItem>
    fun replaceAll(libraries: List<LibraryItem>)
}

class InMemoryLibraryCache : LibraryCache {
    private var snapshot: List<LibraryItem> = emptyList()
    override fun readAll(): List<LibraryItem> = snapshot
    override fun replaceAll(libraries: List<LibraryItem>) {
        snapshot = libraries.toList()
    }
}

/**
 * Network-first library catalog repository with offline cache fallback (MI-132), mirroring `BoardRepository`.
 */
class LibraryRepository(
    private val api: LibraryApi,
    private val cache: LibraryCache = InMemoryLibraryCache(),
) {
    suspend fun load(query: String = ""): AppResult<LibraryCatalogOutcome> =
        try {
            val fresh = api.search(query)
            if (query.isBlank()) {
                cache.replaceAll(fresh)
            }
            AppResult.success(LibraryCatalogOutcome(fresh, CatalogSource.NETWORK))
        } catch (_: LibraryApiUnavailableException) {
            val cached = cache.readAll()
            if (cached.isEmpty()) {
                AppResult.failure(AppError.Network(NetworkKind.OFFLINE))
            } else {
                val filtered = if (query.isBlank()) cached else {
                    val needle = query.trim().lowercase()
                    cached.filter {
                        it.id.contains(needle) ||
                            it.name.lowercase().contains(needle) ||
                            it.summary.lowercase().contains(needle)
                    }
                }
                AppResult.success(LibraryCatalogOutcome(filtered, CatalogSource.CACHE))
            }
        }

    suspend fun resolve(dependencies: List<LibraryDependencyRequest>): AppResult<DependencyLockfile> =
        try {
            AppResult.success(api.resolve(dependencies))
        } catch (e: LibraryResolveConflictException) {
            AppResult.failure(AppError.Conflict("library_dependency", e.message))
        } catch (_: LibraryApiUnavailableException) {
            AppResult.failure(AppError.Network(NetworkKind.OFFLINE))
        }
}
