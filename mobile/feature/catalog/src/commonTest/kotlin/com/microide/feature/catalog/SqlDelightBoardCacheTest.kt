package com.microide.feature.catalog

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.microide.core.db.MicroIdeDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** MI-042 follow-up: SQLDelight-backed [BoardCache] round-trips the catalog and powers the offline fallback. */
class SqlDelightBoardCacheTest {

    private fun newDb(): Pair<JdbcSqliteDriver, MicroIdeDatabase> {
        val driver = JdbcSqliteDriver("jdbc:sqlite:")
        val db = MicroIdeDatabase(driver)
        MicroIdeDatabase.Schema.create(driver)
        return driver to db
    }

    private val sample = listOf(
        Board("arduino:avr:uno", "Arduino Uno", "arduino:avr", "1.8.8", "ARDUINO_STK500"),
        Board(
            "esp32:esp32:esp32s3", "ESP32-S3", "esp32:esp32", "4.0.0", "ESPTOOL",
            options = listOf(BoardOption("FlashSize", "Flash Size", listOf("4MB", "8MB"), "8MB")),
        ),
    )

    @Test
    fun saveLoadRoundTripPreservesOptions() {
        val (driver, db) = newDb()
        val cache = SqlDelightBoardCache(db)
        cache.saveAll(sample)

        assertEquals(2L, cache.count())
        val esp = cache.loadAll().first { it.fqbn == "esp32:esp32:esp32s3" }
        assertEquals("8MB", esp.options.first().defaultValue)
        assertEquals(listOf("4MB", "8MB"), esp.options.first().values)
        driver.close()
    }

    @Test
    fun saveAllAtomicallyReplaces() {
        val (driver, db) = newDb()
        val cache = SqlDelightBoardCache(db)
        cache.saveAll(sample)
        cache.saveAll(sample.take(1)) // replace with a single board

        assertEquals(1L, cache.count())
        assertEquals("arduino:avr:uno", cache.byFqbn("arduino:avr:uno")?.fqbn)
        assertEquals(null, cache.byFqbn("esp32:esp32:esp32s3"))
        driver.close()
    }

    @Test
    fun dataPersistsAcrossReopen() {
        val (driver, db) = newDb()
        SqlDelightBoardCache(db).saveAll(sample)

        val reopened = SqlDelightBoardCache(MicroIdeDatabase(driver))
        assertEquals(2L, reopened.count())
        driver.close()
    }

    @Test
    fun repositoryCachesToSqlDelightAndServesOffline() = runTest {
        val (driver, db) = newDb()
        val cache = SqlDelightBoardCache(db)
        var offline = false

        val engine = MockEngine {
            if (offline) throw RuntimeException("network down")
            respond(
                content = """
                    {"items":[{"fqbn":"arduino:avr:uno","name":"Arduino Uno","packageId":"arduino:avr",
                     "packageVersion":"1.8.8","uploadProtocol":"ARDUINO_STK500","options":[]}],
                     "page":0,"size":20,"totalElements":1,"totalPages":1}
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf("Content-Type", "application/json"),
            )
        }
        val client = HttpClient(engine) {
            expectSuccess = true
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val repo = BoardRepository(KtorBoardApi(client, "https://api.test/api/v1"), cache)

        val online = repo.load()
        assertIs<com.microide.core.common.result.AppResult.Success<CatalogOutcome>>(online)
        assertEquals(CatalogSource.NETWORK, online.value.source)
        assertEquals(1L, cache.count()) // snapshot persisted to SQLDelight

        offline = true
        val fallback = repo.load()
        assertIs<com.microide.core.common.result.AppResult.Success<CatalogOutcome>>(fallback)
        assertEquals(CatalogSource.CACHE, fallback.value.source)
        assertEquals("arduino:avr:uno", fallback.value.boards.single().fqbn)
        driver.close()
    }
}
