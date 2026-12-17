package com.microide.feature.build.local

import com.microide.feature.build.workflow.BuildRequest
import com.microide.feature.build.workflow.BuildWorkflowState
import com.microide.feature.catalog.boards.BoardPlatform
import com.microide.feature.usb.upload.UploadProtocol
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LocalBuildOrchestratorTest {

    /** In-memory file system + scripted "compiler" that records every invocation. */
    private class FakeHost : BuildHost {
        val files = HashMap<String, ByteArray>()
        val invocations = ArrayList<ToolInvocation>()
        var failCompileOf: String? = null
        var sizeOutput = ".data 10 0\n.text 900 0\n.bss 200 0\nTotal 1110\n"
        private var clock = 1L

        private val mtimes = HashMap<String, Long>()

        override fun exists(path: String) = files.containsKey(path) || isDirectory(path)
        override fun isDirectory(path: String) = files.keys.any { it.startsWith("$path/") }
        override fun list(path: String): List<String> =
            files.keys.filter { it.startsWith("$path/") }.map { it.removePrefix("$path/").substringBefore('/') }.distinct()
        override fun readText(path: String) = files[path]?.decodeToString()
        override fun readBytes(path: String) = files[path]
        override fun writeText(path: String, text: String) = writeBytes(path, text.encodeToByteArray())
        override fun writeBytes(path: String, bytes: ByteArray) { files[path] = bytes; mtimes[path] = clock++ }
        override fun mkdirs(path: String) = Unit
        override fun deleteRecursively(path: String) { files.keys.removeAll { it == path || it.startsWith("$path/") } }
        override fun lastModified(path: String) = mtimes[path] ?: 0L
        override fun md5(bytes: ByteArray) = ByteArray(16)
        override fun sha256(bytes: ByteArray) = ByteArray(32)

        override suspend fun exec(invocation: ToolInvocation): ExecResult {
            invocations += invocation
            val args = invocation.args
            val out = args.indexOf("-o").takeIf { it >= 0 }?.let { args[it + 1] }
            return when {
                invocation.executable.endsWith("size") -> ExecResult(0, sizeOutput)
                invocation.executable.endsWith("objcopy") -> {
                    writeText(args.last(), ":00000001FF\n"); ExecResult(0, "")
                }
                invocation.executable.endsWith("ar") -> { writeText(args[1], "!<arch>"); ExecResult(0, "") }
                failCompileOf != null && args.any { it.endsWith(failCompileOf!!) } ->
                    ExecResult(1, "main.ino:4:3: error: 'foo' was not declared in this scope")
                out != null && out.endsWith(".elf") -> {
                    writeBytes(out, testElf(0x40100004, listOf(Triple(".irom0.text", 0x40201010L, ByteArray(64) { 1 }), Triple(".text", 0x40100000L, ByteArray(16) { 2 }))))
                    ExecResult(0, "")
                }
                out != null -> { writeText(out, "obj"); ExecResult(0, "") }
                else -> ExecResult(0, "")
            }
        }
    }

    private class FakeToolchains(private val root: String) : ToolchainProvider {
        override fun isAvailable(platform: BoardPlatform) = true
        override suspend fun ensureInstalled(platform: BoardPlatform, onProgress: (String) -> Unit): ToolchainResult =
            ToolchainResult.Ready(
                InstalledToolchain(
                    platform = platform,
                    version = "test-1",
                    root = root,
                    tools = listOf("gcc", "g++", "ar", "objcopy", "size").associateWith { "$root/bin/avr-$it" },
                    env = mapOf("GCC_EXEC_PREFIX" to "$root/lib/gcc/"),
                    coreDir = "$root/hardware/avr",
                ),
            )
    }

    private fun setup(): Pair<FakeHost, LocalBuildOrchestrator> {
        val host = FakeHost()
        val core = "/tc/hardware/avr"
        host.writeText("$core/cores/arduino/main.cpp", "int main(){}")
        host.writeText("$core/cores/arduino/wiring.c", "")
        host.writeText("$core/cores/arduino/Arduino.h", "")
        host.writeText("$core/variants/standard/pins_arduino.h", "")
        host.writeText("$core/libraries/Wire/src/Wire.h", "")
        host.writeText("$core/libraries/Wire/src/Wire.cpp", "#include <Wire.h>")
        host.writeText("$core/libraries/Wire/examples/x/x.ino", "")
        val sources = listOf(
            SketchSource("src/main.ino", "#include <Wire.h>\n#include \"pins.h\"\nvoid setup() { go(); }\nvoid loop() {}\nvoid go() {}\n"),
            SketchSource("src/pins.h", "#pragma once"),
        )
        val orchestrator = LocalBuildOrchestrator(host, FakeToolchains("/tc"), "/build", "/cache", sources = { sources })
        return host to orchestrator
    }

    @Test
    fun avrBuildCompilesSketchLibraryAndCoreThenProducesHexArtifact() = runTest {
        val (host, orchestrator) = setup()
        orchestrator.build(BuildRequest("arduino:avr:uno"))

        val state = orchestrator.state.value
        assertIs<BuildWorkflowState.Succeeded>(state)
        val artifact = state.artifact!!
        assertEquals("sketch.hex", artifact.fileName)
        assertEquals(UploadProtocol.AVR_STK500, artifact.protocol)
        assertEquals(115200, artifact.uploadSpeed)
        assertTrue(state.memorySummary!!.startsWith("Flash 910/32256"))

        val sketchCompile = host.invocations.first { it.args.any { a -> a.endsWith("sketch.ino.cpp") } }
        assertTrue("-mmcu=atmega328p" in sketchCompile.args)
        assertTrue("-DARDUINO_AVR_UNO" in sketchCompile.args)
        assertTrue("-DF_CPU=16000000L" in sketchCompile.args)
        assertTrue(sketchCompile.args.any { it == "-I/tc/hardware/avr/libraries/Wire/src" })
        assertTrue(host.readText("/build/arduino_avr_uno/sketch/src/sketch.ino.cpp")!!.contains("void go();"))
        assertTrue(host.exists("/build/arduino_avr_uno/sketch/src/pins.h"))
        assertTrue(host.invocations.any { it.args.any { a -> a.endsWith("Wire/src/Wire.cpp") } })
        assertTrue(host.invocations.none { it.args.any { a -> a.contains("examples") } })
        assertTrue(host.exists("/cache/core/arduino_avr_uno-16000000L-test-1-nolto/core.a"))
        val link = host.invocations.first { it.args.contains("-Wl,--gc-sections") }
        assertTrue(link.args.last() == "-lm")
        assertEquals("/tc/lib/gcc/", link.env["GCC_EXEC_PREFIX"])
    }

    @Test
    fun secondBuildReusesCachedCore() = runTest {
        val (host, orchestrator) = setup()
        orchestrator.build(BuildRequest("arduino:avr:uno"))
        val firstCount = host.invocations.count { it.args.any { a -> a.contains("/cores/arduino/") } }
        host.invocations.clear()
        orchestrator.build(BuildRequest("arduino:avr:uno"))
        assertTrue(firstCount >= 2)
        assertEquals(0, host.invocations.count { it.args.any { a -> a.contains("/cores/arduino/") && a.endsWith(".cpp") } })
        assertIs<BuildWorkflowState.Succeeded>(orchestrator.state.value)
    }

    @Test
    fun compilerErrorBecomesFailedStateWithDiagnostics() = runTest {
        val (host, orchestrator) = setup()
        host.failCompileOf = "sketch.ino.cpp"
        orchestrator.build(BuildRequest("arduino:avr:uno"))
        val state = orchestrator.state.value
        assertIs<BuildWorkflowState.Failed>(state)
        assertTrue(state.diagnostics.any { it.contains("main.ino:4:3: error") })
    }

    @Test
    fun oversizedSketchFailsSizeCheck() = runTest {
        val (host, orchestrator) = setup()
        host.sizeOutput = ".text 40000 0\n.data 0 0\n"
        orchestrator.build(BuildRequest("arduino:avr:uno"))
        val state = orchestrator.state.value
        assertIs<BuildWorkflowState.Failed>(state)
        assertTrue(state.diagnostics.any { it.contains("Sketch too big") })
    }

    @Test
    fun megaUsesStk500v2AndLeonardoUsbDefines() = runTest {
        val (host, orchestrator) = setup()
        host.writeText("/tc/hardware/avr/variants/mega/pins_arduino.h", "")
        host.writeText("/tc/hardware/avr/variants/leonardo/pins_arduino.h", "")
        orchestrator.build(BuildRequest("arduino:avr:mega"))
        assertEquals(UploadProtocol.AVR_STK500V2, (orchestrator.state.value as BuildWorkflowState.Succeeded).artifact!!.protocol)
        host.invocations.clear()
        orchestrator.build(BuildRequest("arduino:avr:leonardo"))
        val compile = host.invocations.first { it.args.any { a -> a.endsWith("sketch.ino.cpp") } }
        assertTrue("-DUSB_PID=0x8036" in compile.args)
        assertTrue("-mmcu=atmega32u4" in compile.args)
    }

    @Test
    fun unknownBoardFailsWithClearMessage() = runTest {
        val (_, orchestrator) = setup()
        orchestrator.build(BuildRequest("vendor:arch:nope"))
        assertTrue((orchestrator.state.value as BuildWorkflowState.Failed).diagnostics.any { it.contains("not available for offline builds") })
    }

    @Test
    fun esp8266BuildsSingleImageAtZero() = runTest {
        val (host, orchestrator) = setup()
        val core = "/tc/hardware/avr"
        host.writeText("$core/cores/esp8266/core_esp8266_main.cpp", "")
        host.writeText("$core/variants/nodemcu/pins_arduino.h", "")

        orchestrator.build(BuildRequest("esp8266:esp8266:nodemcuv2"))
        val failed = orchestrator.state.value as BuildWorkflowState.Failed
        assertTrue(failed.diagnostics.any { it.contains("eboot.elf") })

        host.writeBytes("$core/bootloaders/eboot/eboot.elf", testElf(0x4010F000, listOf(Triple(".text", 0x4010F000L, ByteArray(32)))))
        host.invocations.clear()
        orchestrator.build(BuildRequest("esp8266:esp8266:nodemcuv2"))
        val artifact = (orchestrator.state.value as BuildWorkflowState.Succeeded).artifact!!
        assertEquals(UploadProtocol.ESP_SERIAL, artifact.protocol)
        assertEquals(listOf(0), artifact.regions.map { it.offset })
        assertEquals(0xE9, artifact.bytes[0].toInt() and 0xFF)
        assertEquals(0xE9, artifact.bytes[4096].toInt() and 0xFF)

        val prelink = host.invocations.first { "-CC" in it.args }
        assertTrue(prelink.args.last().endsWith("/ld/local.eagle.app.v6.common.ld"))
        val link = host.invocations.first { it.args.any { a -> a.startsWith("-T") } }
        assertTrue("-Teagle.flash.4m2m.ld" in link.args)
        val compile = host.invocations.first { it.args.any { a -> a.endsWith("sketch.ino.cpp") } }
        assertTrue("-DARDUINO_ARCH_ESP8266" in compile.args)
        assertTrue("-DFLASHMODE_DIO" in compile.args)
    }
}
