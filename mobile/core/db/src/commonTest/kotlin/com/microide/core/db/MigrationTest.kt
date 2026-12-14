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

    @Test
    fun migrationV1toV4CreatesLocalProjectWithRemoteId() {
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

        MicroIdeDatabase.Schema.migrate(driver, 1, 4)

        val db = MicroIdeDatabase(driver)
        db.local_projectQueries.upsert("local-1", "server-uuid-1", "Blink", "arduino:avr:uno", "void setup(){}", 0L, 2L, 100L)
        val row = db.local_projectQueries.selectById("local-1").executeAsOne()
        assertEquals("server-uuid-1", row.remote_id)
        assertEquals(2L, row.base_version)

        driver.close()
    }

    @Test
    fun migrationV3toV4PreservesExistingLocalProjectsAndAddsRemoteId() {
        val driver = JdbcSqliteDriver(IN_MEMORY)
        driver.execute(
            null,
            """
            CREATE TABLE local_project (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                board_fqbn TEXT NOT NULL,
                content TEXT NOT NULL,
                dirty INTEGER NOT NULL,
                base_version INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
            0,
        )
        driver.execute(null, "PRAGMA user_version = 3", 0)
        driver.execute(
            null,
            "INSERT INTO local_project(id, name, board_fqbn, content, dirty, base_version, updated_at) VALUES ('p1', 'Legacy', 'arduino:avr:uno', 'code', 1, 3, 42)",
            0,
        )

        MicroIdeDatabase.Schema.migrate(driver, 3, 4)

        val db = MicroIdeDatabase(driver)
        val row = db.local_projectQueries.selectById("p1").executeAsOne()
        assertEquals("Legacy", row.name)
        assertEquals(3L, row.base_version)
        assertNull(row.remote_id)

        driver.close()
    }

    private companion object {
        const val IN_MEMORY = "jdbc:sqlite:"
    }
}
