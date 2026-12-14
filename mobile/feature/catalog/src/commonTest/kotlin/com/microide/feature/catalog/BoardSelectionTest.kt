package com.microide.feature.catalog

import com.microide.core.common.result.AppResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BoardSelectionTest {

    private val catalog = DemoBoardApi.defaultBoards()

    @Test
    fun selectFromBoardSetsFqbn() {
        val draft = ProjectDraft("p1", "Sketch")
        val updated = BoardSelection.select(draft, catalog.first { it.fqbn == "esp32:esp32:esp32s3" })
        assertEquals("esp32:esp32:esp32s3", updated.boardFqbn)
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
    fun freshDraftIsIncomplete() {
        assertFalse(BoardSelection.isComplete(ProjectDraft("p1", "Sketch")))
    }
}
