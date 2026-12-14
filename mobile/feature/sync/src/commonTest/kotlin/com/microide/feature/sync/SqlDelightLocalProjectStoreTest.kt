package com.microide.feature.sync

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.microide.core.db.MicroIdeDatabase
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SqlDelightLocalProjectStoreTest {

    private fun newDriver(): JdbcSqliteDriver {
        val driver = JdbcSqliteDriver("jdbc:sqlite:")
        MicroIdeDatabase.Schema.create(driver)
        return driver
    }

    @Test
    fun crudRoundTrip() {
        val driver = newDriver()
        val store = SqlDelightLocalProjectStore(MicroIdeDatabase(driver))
        store.put("a", LocalEntry(ProjectSnapshot("a", "P", "arduino:avr:uno", "hello", 5L), dirty = true, baseVersion = 5L))

        assertEquals(1L, store.count())
        val got = store.get("a")!!
        assertEquals("hello", got.snapshot.content)
        assertTrue(got.dirty)
        assertEquals(5L, got.baseVersion)
        assertEquals(setOf("a"), store.keys())

        store.remove("a")
        assertNull(store.get("a"))
        driver.close()
    }

    @Test
    fun dataPersistsAcrossStoreReopen() {
        val driver = newDriver()
        SqlDelightLocalProjectStore(MicroIdeDatabase(driver))
            .put("a", LocalEntry(ProjectSnapshot("a", "P", "b", "v1", 1L), dirty = false, baseVersion = 1L))

        // A fresh store instance over the same database (simulates app restart) reads committed data.
        val reopened = SqlDelightLocalProjectStore(MicroIdeDatabase(driver))
        assertEquals("v1", reopened.get("a")?.snapshot?.content)
        driver.close()
    }

    @Test
    fun atomicReplaceAllSwapsWholeSet() {
        val driver = newDriver()
        val store = SqlDelightLocalProjectStore(MicroIdeDatabase(driver))
        store.put("x", LocalEntry(ProjectSnapshot("x", "P", "b", "old", 1L), dirty = false, baseVersion = 1L))

        store.replaceAll(
            listOf(
                LocalEntry(ProjectSnapshot("a", "A", "b", "1", 1L), dirty = false, baseVersion = 1L),
                LocalEntry(ProjectSnapshot("b", "B", "b", "2", 1L), dirty = true, baseVersion = 1L),
            ),
        )
        assertEquals(2L, store.count())
        assertNull(store.get("x"))
        driver.close()
    }

    @Test
    fun syncEngineWithSqlDelightStorePushesAndPersists() = runTest {
        val driver = newDriver()
        val api = FakeProjectApi()
        api.seed(ProjectSnapshot("a", "P", "arduino:avr:uno", "shared", 5L))
        val store = SqlDelightLocalProjectStore(MicroIdeDatabase(driver))
        store.put("a", LocalEntry(ProjectSnapshot("a", "P", "arduino:avr:uno", "shared", 5L), dirty = false, baseVersion = 5L))
        val engine = ProjectSyncEngine(api, store)

        engine.editLocally(ProjectSnapshot("a", "P", "arduino:avr:uno", "local-edit", 5L))
        assertIs<SyncState.UpToDate>(engine.sync())
        assertEquals("local-edit", api.remote["a"]?.content)

        val reopened = SqlDelightLocalProjectStore(MicroIdeDatabase(driver))
        assertEquals("local-edit", reopened.get("a")?.snapshot?.content)
        assertFalse(reopened.get("a")!!.dirty)
        driver.close()
    }

    @Test
    fun remoteIdMappingPersistsAcrossStoreReopen() = runTest {
        val driver = newDriver()
        val api = FakeProjectApi(assignServerIds = true)
        val store = SqlDelightLocalProjectStore(MicroIdeDatabase(driver))
        val engine = ProjectSyncEngine(api, store)

        engine.editLocally(ProjectSnapshot("local-1", "Blink", "arduino:avr:uno", "void setup(){}", 0L))
        assertIs<SyncState.UpToDate>(engine.sync())

        val reopened = SqlDelightLocalProjectStore(MicroIdeDatabase(driver))
        val entry = reopened.get("local-1")!!
        assertEquals("srv-1", entry.remoteId)
        assertFalse(entry.dirty)
        assertEquals(api.remote["srv-1"]?.version, entry.baseVersion)
        driver.close()
    }
}
