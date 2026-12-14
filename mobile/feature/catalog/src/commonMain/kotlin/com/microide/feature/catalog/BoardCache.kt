package com.microide.feature.catalog

/**
 * Local catalog snapshot used when the network is unavailable (MI-042, cached fallback per MI-014). The
 * production implementation persists to SQLDelight (core/db); [InMemoryBoardCache] backs the PoC and tests.
 */
interface BoardCache {
    fun saveAll(boards: List<Board>)
    fun loadAll(): List<Board>
}

class InMemoryBoardCache : BoardCache {
    private val boards = mutableListOf<Board>()
    override fun saveAll(boards: List<Board>) {
        this.boards.clear()
        this.boards.addAll(boards)
    }

    override fun loadAll(): List<Board> = boards.toList()
}
