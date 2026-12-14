package com.microide.app.di

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.microide.core.common.logging.NoOpLogger
import com.microide.core.common.result.AppResult
import com.microide.core.db.MicroIdeDatabase
import com.microide.feature.catalog.BoardApi
import com.microide.feature.catalog.CatalogOutcome
import com.microide.feature.catalog.CatalogSource
import com.microide.feature.catalog.CatalogUnavailableException
import com.microide.feature.catalog.DemoBoardApi
import com.microide.feature.catalog.InMemoryBoardCache
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

/** MI-042f/fw: the app graph injects a platform SQLDelight cache + the board transport (Demo vs Ktor). */
class AppGraphWiringTest {

    @Test
    fun boardRepositoryPersistsToSqlDelightWhenDatabaseInjected() = runTest {
        val driver = JdbcSqliteDriver("jdbc:sqlite:")
        val db = MicroIdeDatabase(driver)
        MicroIdeDatabase.Schema.create(driver)

        val graph = AppGraph(logger = NoOpLogger, database = db, boardApiOverride = DemoBoardApi())
        val outcome = graph.boardRepository.load()
        assertIs<AppResult.Success<CatalogOutcome>>(outcome)
        assertEquals(CatalogSource.NETWORK, outcome.value.source)
        // The snapshot was written through the injected SQLDelight cache, not an in-memory one.
        assertEquals(2L, db.boardQueries.count().executeAsOne())
        driver.close()
    }

    @Test
    fun boardRepositoryFallsBackToCacheOffline() = runTest {
        val driver = JdbcSqliteDriver("jdbc:sqlite:")
        val db = MicroIdeDatabase(driver)
        MicroIdeDatabase.Schema.create(driver)
        AppGraph(logger = NoOpLogger, database = db, boardApiOverride = DemoBoardApi()).boardRepository.load()

        val offlineApi = object : BoardApi {
            override suspend fun list(query: String, page: Int, size: Int) = throw CatalogUnavailableException("offline")
            override suspend fun detail(fqbn: String) = throw CatalogUnavailableException("offline")
            override suspend fun packages(fqbn: String) = throw CatalogUnavailableException("offline")
        }
        val outcome = AppGraph(logger = NoOpLogger, database = db, boardApiOverride = offlineApi).boardRepository.load()
        assertIs<AppResult.Success<CatalogOutcome>>(outcome)
        assertEquals(CatalogSource.CACHE, outcome.value.source)
        driver.close()
    }

    @Test
    fun boardRepositoryIsLazilySingleton() {
        val graph = AppGraph(logger = NoOpLogger, boardCacheOverride = InMemoryBoardCache())
        assertSame(graph.boardRepository, graph.boardRepository)
    }

    @Test
    fun boardApiBaseUrlWiresKtorNetworkPathNotDemo() = runTest {
        // No override, empty cache: an unreachable base URL must go through KtorBoardApi (network) and fail,
        // proving AppGraph used the real transport rather than the offline DemoBoardApi (which would succeed).
        val graph = AppGraph(
            logger = NoOpLogger,
            boardApiBaseUrl = "http://127.0.0.1:1/api/v1",
            boardCacheOverride = InMemoryBoardCache(),
        )
        assertIs<AppResult.Failure>(graph.boardRepository.load())
    }
}
