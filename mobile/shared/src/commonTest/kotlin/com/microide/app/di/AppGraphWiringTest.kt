package com.microide.app.di

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.microide.core.common.logging.NoOpLogger
import com.microide.core.db.MicroIdeDatabase
import com.microide.feature.catalog.CatalogSource
import com.microide.feature.catalog.DemoBoardApi
import com.microide.feature.catalog.InMemoryBoardCache
import com.microide.core.common.result.AppResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

/** MI-042f: the app graph injects a platform SQLDelight cache + board transport into the board repository. */
class AppGraphWiringTest {

    @Test
    fun boardRepositoryPersistsToSqlDelightWhenDatabaseInjected() = runTest {
        val driver = JdbcSqliteDriver("jdbc:sqlite:")
        val db = MicroIdeDatabase(driver)
        MicroIdeDatabase.Schema.create(driver)

        val graph = AppGraph(logger = NoOpLogger, database = db, boardApiOverride = DemoBoardApi())
        val outcome = graph.boardRepository.load()
        assertIs<AppResult.Success<*>>(outcome)
        assertEquals(CatalogSource.NETWORK, (outcome.value as com.microide.feature.catalog.CatalogOutcome).source)
        // The snapshot was written through the injected SQLDelight cache, not an in-memory one.
        assertEquals(2L, db.boardQueries.count().executeAsOne())
        driver.close()
    }

    @Test
    fun boardRepositoryFallsBackToCacheOffline() = runTest {
        val driver = JdbcSqliteDriver("jdbc:sqlite:")
        val db = MicroIdeDatabase(driver)
        MicroIdeDatabase.Schema.create(driver)
        val graph = AppGraph(logger = NoOpLogger, database = db, boardApiOverride = DemoBoardApi())
        graph.boardRepository.load() // populate the SQLDelight cache

        val offline = AppGraph(
            logger = NoOpLogger,
            database = db,
            boardApiOverride = object : com.microide.feature.catalog.BoardApi {
                override suspend fun list(query: String, page: Int, size: Int) =
                    throw com.microide.feature.catalog.CatalogUnavailableException("offline")

                override suspend fun detail(fqbn: String) = throw com.microide.feature.catalog.CatalogUnavailableException("offline")

                override suspend fun packages(fqbn: String) = throw com.microide.feature.catalog.CatalogUnavailableException("offline")
            },
        )
        val outcome = offline.boardRepository.load()
        assertIs<AppResult.Success<*>>(outcome)
        assertEquals(CatalogSource.CACHE, (outcome.value as com.microide.feature.catalog.CatalogOutcome).source)
        driver.close()
    }

    @Test
    fun boardRepositoryIsLazilySingleton() {
        val graph = AppGraph(logger = NoOpLogger, boardCacheOverride = InMemoryBoardCache())
        assertSame(graph.boardRepository, graph.boardRepository)
    }
}
