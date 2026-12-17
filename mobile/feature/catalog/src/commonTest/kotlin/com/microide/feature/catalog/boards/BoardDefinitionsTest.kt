package com.microide.feature.catalog.boards

import com.microide.feature.catalog.BoardConfig
import com.microide.feature.catalog.BoardConfigResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BoardDefinitionsTest {

    @Test
    fun ships18UniqueBoardsAcrossAllFamilies() {
        val all = BoardDefinitions.all
        assertEquals(18, all.size)
        assertEquals(all.size, all.map { it.fqbn }.toSet().size)
        assertEquals(13, all.count { it.platform == BoardPlatform.AVR })
        assertEquals(3, all.count { it.platform in setOf(BoardPlatform.ESP32, BoardPlatform.ESP32S3, BoardPlatform.ESP32C3) })
        assertEquals(2, all.count { it.platform == BoardPlatform.ESP8266 })
    }

    @Test
    fun uploadSettingsMatchBoardsTxt() {
        assertEquals(UploadMethod.STK500V1, BoardDefinitions.find("arduino:avr:uno")!!.upload.method)
        assertEquals(115200, BoardDefinitions.find("arduino:avr:uno")!!.upload.speed)
        assertEquals(57600, BoardDefinitions.find("arduino:avr:nano_ch340g")!!.upload.speed)
        assertEquals(UploadMethod.STK500V2, BoardDefinitions.find("arduino:avr:mega")!!.upload.method)
        val leonardo = BoardDefinitions.find("arduino:avr:leonardo")!!
        assertEquals(UploadMethod.AVR109, leonardo.upload.method)
        assertTrue(leonardo.upload.use1200bpsTouch)
        assertEquals("8000000L", BoardDefinitions.find("arduino:avr:pro3v3")!!.build.fCpu)
        assertTrue(BoardDefinitions.all.all { it.upload.maximumSize <= it.memory.flash })
    }

    @Test
    fun everyCatalogProjectionHasAValidDefaultConfig() {
        BoardDefinitions.catalogBoards().forEach { board ->
            assertIs<BoardConfigResult.Valid>(BoardConfig.fromBoard(board).validate(board), board.fqbn)
        }
    }

    @Test
    fun ch340IsMatchedToCloneBoards() {
        val matches = BoardDefinitions.matchUsb(0x1A86, 0x7523).map { it.fqbn }
        assertTrue("arduino:avr:unoch340g" in matches)
        assertTrue("arduino:avr:mega_ch340g" in matches)
    }

    @Test
    fun offlineFirstApiWorksWithoutRemote() = runTest {
        val api = OfflineFirstBoardApi(remote = null)
        assertEquals(18L, api.list("", 0, 50).totalElements)
        assertEquals(listOf("esp32:esp32:esp32s3"), api.list("S3", 0, 50).items.map { it.fqbn })
        assertEquals("Arduino Mega 2560", api.detail("arduino:avr:mega").name)
    }
}
