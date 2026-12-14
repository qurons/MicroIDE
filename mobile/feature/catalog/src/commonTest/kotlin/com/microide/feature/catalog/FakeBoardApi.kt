package com.microide.feature.catalog

/** Controllable [BoardApi] for tests: flips [offline] to exercise the cached-fallback path (MI-042). */
class FakeBoardApi(
    var offline: Boolean = false,
    val boards: List<Board> = DemoBoardApi.defaultBoards(),
) : BoardApi {

    private val delegate = DemoBoardApi(boards)

    override suspend fun list(query: String, page: Int, size: Int): BoardPage {
        if (offline) throw CatalogUnavailableException("offline")
        return delegate.list(query, page, size)
    }

    override suspend fun detail(fqbn: String): Board {
        if (offline) throw CatalogUnavailableException("offline")
        return delegate.detail(fqbn)
    }

    override suspend fun packages(fqbn: String): List<PackageVersion> {
        if (offline) throw CatalogUnavailableException("offline")
        return delegate.packages(fqbn)
    }
}
