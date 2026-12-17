package com.microide.feature.build.offline

import com.microide.feature.catalog.BoardDefinitions
import com.microide.feature.catalog.BoardPlatform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class OfflineBuildOrchestratorTest {

    @Test
    fun `preprocessor injects Arduino header and auto-generates forward prototypes`() {
        val cpp = SketchPreprocessor.preprocess(
            mapOf(
                "src/main.ino" to """
                    // void fakeInComment() { }
                    void setup() {
                      blinkOnce(200);
                    }
                    void blinkOnce(int ms) {
                      delay(ms);
                    }
                    void loop() { blinkOnce(500); }
                """.trimIndent(),
            ),
        )
        assertTrue(cpp.contains("#include <Arduino.h>"))
        assertTrue(cpp.contains("void setup();"))
        assertTrue(cpp.contains("void blinkOnce(int ms);"))
        assertTrue(cpp.contains("void loop();"))
        assertTrue(!cpp.contains("void fakeInComment();"))
    }

    @Test
    fun `board catalog exposes all 18 boards across AVR, ESP32, and ESP8266`() {
        assertEquals(18, BoardDefinitions.boards.size)
        val grouped = BoardDefinitions.groupedByPlatform()
        assertEquals(13, grouped[BoardPlatform.AVR]?.size)
        assertEquals(1, grouped[BoardPlatform.ESP32]?.size)
        assertEquals(1, grouped[BoardPlatform.ESP32S3]?.size)
        assertEquals(1, grouped[BoardPlatform.ESP32C3]?.size)
        assertEquals(2, grouped[BoardPlatform.ESP8266]?.size)
    }

    @Test
    fun `offline orchestrator runs full 5-stage AVR pipeline with fake toolchain`() {
        val fakeRunner = object : ToolchainRunner {
            override fun inspectToolchain(platform: BoardPlatform) =
                ToolchainStatus(platform, available = true, binaryPath = "/fake/bin/avr-g++", versionSummary = "avr-g++ 12.2.0")

            override fun prepareBuildWorkspace(buildId: String, files: Map<String, String>) = "/tmp/$buildId"

            override fun execute(platform: BoardPlatform, binary: String, args: List<String>, workingDir: String): ProcessOutcome =
                when {
                    binary.endsWith("size") -> ProcessOutcome(0, "   text\t   data\t    bss\t    dec\t    hex\tfilename\n   1024\t     16\t     32\t   1072\t    430\tfirmware.elf")
                    else -> ProcessOutcome(0, "ok")
                }

            override fun readOutputFile(path: String): ByteArray = ":00000001FF\n".encodeToByteArray()

            override fun cleanupWorkspace(workingDir: String) = Unit
        }

        val orchestrator = OfflineBuildOrchestrator(fakeRunner)
        val stages = mutableListOf<OfflineBuildStage>()
        val result = orchestrator.build(
            boardId = "arduino:avr:uno",
            sourceFiles = mapOf("src/main.ino" to "void setup() {}\nvoid loop() {}"),
            onProgress = { stages += it.stage },
        )

        val ok = assertIs<OfflineBuildResult.Success>(result)
        assertEquals(OutputFormat.HEX, ok.format)
        assertEquals("arduino:avr:uno", ok.artifact.boardFqbn)
        assertEquals(1040L, ok.memoryUsage.flashUsedBytes)
        assertEquals(48L, ok.memoryUsage.ramUsedBytes)
        assertTrue(stages.containsAll(listOf(OfflineBuildStage.PREPROCESS, OfflineBuildStage.COMPILE, OfflineBuildStage.LINK, OfflineBuildStage.PACKAGE, OfflineBuildStage.SIZE_CHECK)))
    }

    @Test
    fun `offline orchestrator reports missing toolchain cleanly without crashing`() {
        val absentRunner = object : ToolchainRunner {
            override fun inspectToolchain(platform: BoardPlatform) = ToolchainStatus(platform, available = false)
            override fun prepareBuildWorkspace(buildId: String, files: Map<String, String>) = "/tmp/$buildId"
            override fun execute(platform: BoardPlatform, binary: String, args: List<String>, workingDir: String) = ProcessOutcome(127, "missing")
            override fun readOutputFile(path: String): ByteArray? = null
            override fun cleanupWorkspace(workingDir: String) = Unit
        }

        val res = OfflineBuildOrchestrator(absentRunner).build(
            boardId = "esp32:esp32:esp32s3",
            sourceFiles = mapOf("src/main.ino" to "void setup() {}\nvoid loop() {}"),
        )
        val err = assertIs<OfflineBuildResult.Error>(res)
        assertTrue(err.missingToolchain)
        assertTrue(err.message.contains("xtensa-esp32s3-elf-g++"))
    }
}
