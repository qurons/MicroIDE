package com.microide.core.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CRUD proof for the SQLDelight persistence decision (MI-014 acceptance: "Android CRUD test o'tadi").
 * Runs against an in-memory JVM SQLite driver via the Android host-test variant.
 */
class ProjectRepositoryTest {

    private fun newRepo(): ProjectRepository {
        val driver = JdbcSqliteDriver(IN_MEMORY)
        MicroIdeDatabase.Schema.create(driver)
        return ProjectRepository(MicroIdeDatabase(driver))
    }

    @Test
    fun createReturnsIdAndReadsBack() {
        val repo = newRepo()
        val id = repo.create("Blink", "arduino:avr:uno", 1000L)
        assertTrue(id > 0)
        val row = repo.get(id)
        assertNotNull(row)
        assertEquals("Blink", row.name)
        assertEquals("arduino:avr:uno", row.boardFqbn)
        assertEquals(1000L, row.createdAt)
    }

    @Test
    fun listIsOrderedByCreatedAtDesc() {
        val repo = newRepo()
        repo.create("older", null, 1L)
        repo.create("newer", null, 2L)
        assertEquals(listOf("newer", "older"), repo.list().map { it.name })
    }

    @Test
    fun renameAndDeleteRoundTrip() {
        val repo = newRepo()
        val id = repo.create("old", null, 1L)
        repo.rename(id, "new")
        assertEquals("new", repo.get(id)?.name)
        repo.delete(id)
        assertNull(repo.get(id))
        assertEquals(0L, repo.count())
    }

    @Test
    fun boardFqbnIsNullable() {
        val repo = newRepo()
        val id = repo.create("no-board", null, 1L)
        assertNull(repo.get(id)?.boardFqbn)
    }

    private companion object {
        const val IN_MEMORY = "jdbc:sqlite:"
    }
}
