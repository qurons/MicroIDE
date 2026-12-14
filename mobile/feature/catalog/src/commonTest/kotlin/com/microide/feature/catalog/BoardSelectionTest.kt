package com.microide.feature.catalog

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BoardSelectionTest {

    private val catalog = DemoBoardApi.defaultBoards()

    @Test
    fun selectFromBoardSetsFqbnAndDefaultOptions() {
        val draft = ProjectDraft("p1", "Sketch")
        val esp32 = catalog.first { it.fqbn == "esp32:esp32:esp32s3" }
        val updated = BoardSelection.select(draft, esp32)
        assertEquals("esp32:esp32:esp32s3", updated.boardFqbn)
        assertEquals(BoardConfig.fromBoard(esp32).selections, updated.boardOptions)
        assertEquals(BoardConfig("esp32:esp32:esp32s3", updated.boardOptions), updated.boardConfig)
        assertTrue(BoardSelection.isComplete(updated))
    }

    @Test
    fun selectByFqbnValidatesAgainstCatalog() {
        val draft = ProjectDraft("p1", "Sketch")
        val ok = BoardSelection.select(draft, "arduino:avr:uno", catalog)
        assertIs<AppResult.Success<ProjectDraft>>(ok)
        assertEquals("arduino:avr:uno", ok.value.boardFqbn)

        val bad = BoardSelection.select(draft, "atmel:avr:leonardo", catalog)
        assertIs<AppResult.Failure>(bad)
    }

    @Test
    fun selectConfigAttachesChosenOptionsToDraft() {
        val draft = ProjectDraft("p1", "Sketch")
        val esp32 = catalog.first { it.fqbn == "esp32:esp32:esp32s3" }
        val config = BoardConfig.fromBoard(esp32)
            .select(esp32, "FlashSize", "16MB")
            .select(esp32, "PSRAM", "enabled")
        val result = BoardSelection.select(draft, config, catalog)

        assertIs<AppResult.Success<ProjectDraft>>(result)
        assertEquals("esp32:esp32:esp32s3", result.value.boardFqbn)
        assertEquals("16MB", result.value.boardOptions["FlashSize"])
        assertEquals("enabled", result.value.boardOptions["PSRAM"])
        assertEquals(config, result.value.boardConfig)
    }

    @Test
    fun selectConfigRejectsInvalidOptionsOrUnknownBoard() {
        val draft = ProjectDraft("p1", "Sketch")
        val esp32 = catalog.first { it.fqbn == "esp32:esp32:esp32s3" }
        // Missing required PSRAM (no default)
        val missingRequired = BoardSelection.select(draft, BoardConfig.fromBoard(esp32), catalog)
        assertIs<AppResult.Failure>(missingRequired)
        assertIs<AppError.Validation>(missingRequired.error)

        // Illegal option value
        val illegal = BoardConfig(esp32.fqbn, mapOf("FlashSize" to "999MB", "PSRAM" to "enabled"))
        val badOptions = BoardSelection.select(draft, illegal, catalog)
        assertIs<AppResult.Failure>(badOptions)
        assertIs<AppError.Validation>(badOptions.error)

        val unknown = BoardSelection.select(draft, BoardConfig("unknown:arch:board", emptyMap()), catalog)
        assertIs<AppResult.Failure>(unknown)
        assertIs<AppError.NotFound>(unknown.error)

        val mismatch = BoardSelection.select(draft, BoardConfig("arduino:avr:uno", emptyMap()), esp32)
        assertIs<AppResult.Failure>(mismatch)
        assertIs<AppError.Validation>(mismatch.error)
    }

    @Test
    fun freshDraftIsIncomplete() {
        val fresh = ProjectDraft("p1", "Sketch")
        assertFalse(BoardSelection.isComplete(fresh))
        assertNull(fresh.boardConfig)
    }
}
