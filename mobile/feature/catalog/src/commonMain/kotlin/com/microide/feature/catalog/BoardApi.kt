package com.microide.feature.catalog

/** Thrown by [BoardApi] when the catalog server is unreachable — drives the cached-fallback path (MI-042). */
class CatalogUnavailableException(message: String) : RuntimeException(message)

/**
 * Server contract for the board catalog (MI-042), mirroring the MI-041 backend REST API. The repository
 * depends only on this, so the transport (real Ktor HTTP client) is swappable; tests and the app shell use
 * fakes / a demo source.
 */
interface BoardApi {
    suspend fun list(query: String, page: Int, size: Int): BoardPage
    suspend fun detail(fqbn: String): Board
    suspend fun packages(fqbn: String): List<PackageVersion>
}
