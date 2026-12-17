package com.microide.feature.catalog

import com.microide.core.common.result.AppResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BoardRepositoryTest {

    @Test
    fun networkSuccessReturnsFreshAndCaches() = runTest {
        val api = FakeBoardApi(offline = false)
        val cache = InMemoryBoardCache()
        val repo = BoardRepository(api, cache)

        val result = repo.load()
        assertIs<AppResult.Success<CatalogOutcome>>(result)
        assertEquals(CatalogSource.NETWORK, result.value.source)
        assertEquals(DemoBoardApi.defaultBoards().size, result.value.boards.size)
        assertEquals(DemoBoardApi.defaultBoards().size, cache.loadAll().size) // snapshot persisted for offline use
    }

    @Test
    fun networkFailureFallsBackToCache() = runTest {
        val api = FakeBoardApi(offline = false)
        val cache = InMemoryBoardCache()
        val repo = BoardRepository(api, cache)
        repo.load() // populate cache while online

        api.offline = true
        val result = repo.load()
        assertIs<AppResult.Success<CatalogOutcome>>(result)
        assertEquals(CatalogSource.CACHE, result.value.source)
        assertEquals(DemoBoardApi.defaultBoards().size, result.value.boards.size)
    }

    @Test
    fun networkFailureWithEmptyCacheFails() = runTest {
        val api = FakeBoardApi(offline = true)
        val repo = BoardRepository(api, InMemoryBoardCache())

        val result = repo.load()
        assertIs<AppResult.Failure>(result)
    }

    @Test
    fun searchFiltersTheCachedFallback() = runTest {
        val api = FakeBoardApi(offline = false)
        val cache = InMemoryBoardCache()
        val repo = BoardRepository(api, cache)
        repo.load()

        api.offline = true
        val result = repo.load("esp32")
        assertIs<AppResult.Success<CatalogOutcome>>(result)
        assertEquals(CatalogSource.CACHE, result.value.source)
        assertEquals(
            listOf("esp32:esp32:esp32", "esp32:esp32:esp32s3", "esp32:esp32:esp32c3"),
            result.value.boards.map { it.fqbn },
        )
    }

    @Test
    fun paginationPassesThrough() = runTest {
        val api = FakeBoardApi(offline = false)
        val repo = BoardRepository(api, InMemoryBoardCache())

        val page = repo.load(page = 1, size = 1)
        assertIs<AppResult.Success<CatalogOutcome>>(page)
        assertEquals(1, page.value.boards.size)
    }

    @Test
    fun detailFallsBackToCacheWhenOffline() = runTest {
        val api = FakeBoardApi(offline = false)
        val cache = InMemoryBoardCache()
        val repo = BoardRepository(api, cache)
        repo.load()

        api.offline = true
        val result = repo.detail("arduino:avr:uno")
        assertIs<AppResult.Success<Board>>(result)
        assertEquals("Arduino Uno R3", result.value.name)
        assertTrue(repo.packages("arduino:avr:uno").isEmpty()) // packages degrade to empty offline
    }
}
