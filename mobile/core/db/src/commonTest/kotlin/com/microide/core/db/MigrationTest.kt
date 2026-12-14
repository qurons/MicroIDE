package com.microide.core.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Schema migration proof (MI-014 acceptance: "Schema migration test mavjud"). Builds a version-1 table
 * (no boardFqbn), inserts a legacy row, runs the generated `MicroIdeDatabase.Schema.migrate(1 → 2)`
 * (migrations/1.sqm), then verifies the new column exists and prior data is preserved.
 */
class MigrationTest {

    @Test
    fun migrationV1toV2AddsColumnAndPreservesData() {
        val driver = JdbcSqliteDriver(IN_MEMORY)
        // Simulate schema version 1 (before the boardFqbn migration).
        driver.execute(
            null,
            """
            CREATE TABLE project(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent(),
            0,
        )
        driver.execute(null, "PRAGMA user_version = 1", 0)
        driver.execute(null, "INSERT INTO project(name, createdAt) VALUES ('legacy', 5)", 0)

        MicroIdeDatabase.Schema.migrate(driver, 1, 2)

        val repo = ProjectRepository(MicroIdeDatabase(driver))
        val rows = repo.list()
        assertEquals(1, rows.size)
        assertEquals("legacy", rows[0].name)
        assertNull(rows[0].boardFqbn) // new column defaults to null for the migrated row

        // The migrated schema now supports the new column.
        val id = repo.create("new", "esp32:esp32:esp32s3", 9L)
        assertEquals("esp32:esp32:esp32s3", repo.get(id)?.boardFqbn)

        driver.close()
    }

    @Test
    fun migrationV1toV3AddsBoardCacheTable() {
        val driver = JdbcSqliteDriver(IN_MEMORY)
        driver.execute(
            null,
            """
            CREATE TABLE project(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent(),
            0,
        )
        driver.execute(null, "PRAGMA user_version = 1", 0)

        // Applies 1.sqm (project.boardFqbn) then 2.sqm (board cache table) in one migration (MI-042 follow-up).
        MicroIdeDatabase.Schema.migrate(driver, 1, 3)

        val db = MicroIdeDatabase(driver)
        assertEquals(0L, db.boardQueries.count().executeAsOne())
        db.boardQueries.upsert("arduino:avr:uno", "Arduino Uno", "arduino:avr", "1.8.8", "ARDUINO_STK500", "[]")
        assertEquals(1L, db.boardQueries.count().executeAsOne())
        assertEquals("Arduino Uno", db.boardQueries.byFqbn("arduino:avr:uno").executeAsOne().name)

        driver.close()
    }

    private companion object {
        const val IN_MEMORY = "jdbc:sqlite:"
    }
}
