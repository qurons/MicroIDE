package com.microide.feature.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MI-042 option editor: BoardConfig seeds defaults, applies selections, and validates against the schema. */
class BoardConfigTest {

    private val board = Board(
        fqbn = "esp32:esp32:esp32s3",
        name = "ESP32-S3",
        packageId = "esp32:esp32",
        packageVersion = "4.0.0",
        uploadProtocol = "ESPTOOL",
        options = listOf(
            BoardOption("FlashMode", "Flash Mode", listOf("dio", "qio"), "dio"),
            BoardOption("FlashSize", "Flash Size", listOf("4MB", "8MB"), "8MB", required = true),
            BoardOption("PSRAM", "PSRAM", listOf("disabled", "enabled"), null, required = true),
        ),
    )

    @Test
    fun fromBoardSeedsDefaultsLeavingRequiredWithoutDefaultUnset() {
        val config = BoardConfig.fromBoard(board)
        assertEquals("dio", config.valueOf("FlashMode"))
        assertEquals("8MB", config.valueOf("FlashSize"))
        assertNull(config.valueOf("PSRAM"))
    }

    @Test
    fun defaultConfigIsInvalidUntilRequiredOptionIsSet() {
        val result = BoardConfig.fromBoard(board).validate(board)
        assertIs<BoardConfigResult.Invalid>(result)
        assertTrue(result.errors.any { it.contains("PSRAM") })
    }

    @Test
    fun selectingValuesYieldsValidConfig() {
        val config = BoardConfig.fromBoard(board)
            .select(board, "PSRAM", "enabled")
            .select(board, "FlashSize", "4MB")
        val result = config.validate(board)
        assertIs<BoardConfigResult.Valid>(result)
        assertEquals("enabled", result.config.valueOf("PSRAM"))
        assertEquals("4MB", result.config.valueOf("FlashSize"))
    }

    @Test
    fun illegalValueIsRejected() {
        val config = BoardConfig.fromBoard(board).select(board, "FlashSize", "32MB")
        val result = config.validate(board)
        assertIs<BoardConfigResult.Invalid>(result)
        assertTrue(result.errors.any { it.contains("not allowed") })
    }

    @Test
    fun selectIgnoresUnknownOption() {
        val config = BoardConfig.fromBoard(board).select(board, "Nonexistent", "x")
        assertEquals(BoardConfig.fromBoard(board), config)
    }

    @Test
    fun staleSelectionForRemovedOptionIsInvalid() {
        val withStale = BoardConfig("esp32:esp32:esp32s3", mapOf("PSRAM" to "enabled", "Ghost" to "1"))
        val result = withStale.validate(board)
        assertIs<BoardConfigResult.Invalid>(result)
        assertTrue(result.errors.any { it.contains("Unknown option") })
    }
}
