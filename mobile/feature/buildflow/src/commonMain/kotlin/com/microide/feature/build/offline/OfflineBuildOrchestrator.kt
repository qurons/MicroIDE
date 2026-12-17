package com.microide.feature.build.offline

import com.microide.feature.catalog.BoardDefinitions
import com.microide.feature.catalog.BoardPlatform
import com.microide.feature.catalog.BoardSpec
import com.microide.feature.usb.upload.FirmwareArtifact

enum class OfflineBuildStage(val label: String) {
    PREPROCESS("Preprocess .ino → .cpp"),
    COMPILE("Compile C/C++"),
    LINK("Link Firmware"),
    PACKAGE("Generate Binary"),
    SIZE_CHECK("Memory Analysis"),
}

enum class OutputFormat { HEX, BIN }

data class MemoryUsage(
    val flashUsedBytes: Long,
    val flashMaxBytes: Long,
    val ramUsedBytes: Long,
    val ramMaxBytes: Long,
) {
    val flashPercent: Int
        get() = if (flashMaxBytes <= 0L) 0 else ((flashUsedBytes * 100L) / flashMaxBytes).toInt().coerceIn(0, 100)
    val ramPercent: Int
        get() = if (ramMaxBytes <= 0L) 0 else ((ramUsedBytes * 100L) / ramMaxBytes).toInt().coerceIn(0, 100)
}

data class OfflineBuildProgress(
    val stage: OfflineBuildStage,
    val percent: Int,
    val message: String,
)

sealed interface OfflineBuildResult {
    data class Success(
        val artifact: FirmwareArtifact,
        val format: OutputFormat,
        val memoryUsage: MemoryUsage,
        val logs: List<String>,
    ) : OfflineBuildResult

    data class Error(
        val stage: String,
        val message: String,
        val logs: List<String>,
        val missingToolchain: Boolean = false,
    ) : OfflineBuildResult
}

data class ProcessOutcome(val exitCode: Int, val output: String)

data class ToolchainStatus(
    val platform: BoardPlatform,
    val available: Boolean,
    val binaryPath: String? = null,
    val versionSummary: String? = null,
)

/**
 * Platform abstraction for executing bundled cross-compiler binaries (Task 1).
 * On Android, checks `applicationInfo.nativeLibraryDir` (Android 10+ W^X compliant) and
 * `noBackupFilesDir/toolchain/<platform>/bin/`. On iOS/tests, reports unavailable or uses fakes.
 */
interface ToolchainRunner {
    fun inspectToolchain(platform: BoardPlatform): ToolchainStatus
    fun prepareBuildWorkspace(buildId: String, files: Map<String, String>): String
    fun execute(platform: BoardPlatform, binary: String, args: List<String>, workingDir: String): ProcessOutcome
    fun readOutputFile(path: String): ByteArray?
    fun cleanupWorkspace(workingDir: String)
}

/**
 * Offline local compilation orchestrator (Task 1):
 * Preprocesses `.ino` sketches, builds platform-specific `avr-gcc` / `xtensa-esp32*-elf-gcc` commands,
 * links core libraries, packages `.hex`/`.bin`, and computes flash/RAM usage against [BoardDefinitions].
 */
class OfflineBuildOrchestrator(
    private val runner: ToolchainRunner,
) {
    fun build(
        boardId: String,
        sourceFiles: Map<String, String>,
        onProgress: (OfflineBuildProgress) -> Unit = {},
    ): OfflineBuildResult {
        val logs = mutableListOf<String>()
        val board = BoardDefinitions.findById(boardId)
            ?: return OfflineBuildResult.Error("board", "Unknown board definition: $boardId", logs)

        // 1. Preprocess .ino -> .cpp (always runs offline, even for syntax preview)
        onProgress(OfflineBuildProgress(OfflineBuildStage.PREPROCESS, 10, "Preprocessing .ino sketch for ${board.name}…"))
        val inoFiles = sourceFiles.filterKeys { it.endsWith(".ino", ignoreCase = true) }
        val cppUnit = SketchPreprocessor.preprocess(inoFiles)
        logs += "[preprocess] Generated sketch.cpp (${cppUnit.length} chars) for ${board.name} (${board.build.mcu} @ ${board.build.fCpu})"

        // 2. Check local cross-compiler availability
        val status = runner.inspectToolchain(board.platform)
        if (!status.available) {
            val expectedBin = compilerBinaryFor(board.platform)
            val msg = "Offline ${board.platform.displayName} toolchain ($expectedBin) is not bundled on this device yet. Switch to Cloud Build for instant compilation, or install the ARM64 NDK toolchain."
            logs += "[toolchain] $msg"
            return OfflineBuildResult.Error(
                stage = "toolchain",
                message = msg,
                logs = logs,
                missingToolchain = true,
            )
        }
        logs += "[toolchain] Using ${status.binaryPath} (${status.versionSummary ?: "ready"})"

        val buildFiles = buildMap {
            put("sketch.cpp", cppUnit)
            sourceFiles.forEach { (k, v) ->
                if (!k.endsWith(".ino", ignoreCase = true)) {
                    put(k.substringAfterLast('/'), v)
                }
            }
        }
        val workDir = runner.prepareBuildWorkspace("local-${board.boardId}", buildFiles)
        try {
            // 3. Compile
            onProgress(OfflineBuildProgress(OfflineBuildStage.COMPILE, 35, "Compiling sketch.cpp (${board.build.mcu})…"))
            val compiler = compilerBinaryFor(board.platform)
            val compileArgs = compileArgsFor(board, "$workDir/sketch.cpp", "$workDir/sketch.o")
            logs += "[compile] $compiler ${compileArgs.joinToString(" ")}"
            val compileRes = runner.execute(board.platform, compiler, compileArgs, workDir)
            if (compileRes.output.isNotBlank()) logs += compileRes.output.lines()
            if (compileRes.exitCode != 0) {
                return OfflineBuildResult.Error("compile", "Compilation failed (exit ${compileRes.exitCode})", logs)
            }

            // 4. Link
            onProgress(OfflineBuildProgress(OfflineBuildStage.LINK, 70, "Linking firmware.elf…"))
            val linkArgs = linkArgsFor(board, "$workDir/sketch.o", "$workDir/firmware.elf")
            val linkRes = runner.execute(board.platform, compiler, linkArgs, workDir)
            if (linkRes.output.isNotBlank()) logs += linkRes.output.lines()
            if (linkRes.exitCode != 0) {
                return OfflineBuildResult.Error("link", "Linking failed (exit ${linkRes.exitCode})", logs)
            }

            // 5. Package .hex / .bin
            val format = if (board.platform.outputFormat == "hex") OutputFormat.HEX else OutputFormat.BIN
            val outFile = if (format == OutputFormat.HEX) "$workDir/firmware.hex" else "$workDir/firmware.bin"
            onProgress(OfflineBuildProgress(OfflineBuildStage.PACKAGE, 85, "Packaging ${format.name} firmware…"))
            val objcopy = objcopyBinaryFor(board.platform)
            val pkgArgs = if (format == OutputFormat.HEX) {
                listOf("-O", "ihex", "-R", ".eeprom", "$workDir/firmware.elf", outFile)
            } else {
                listOf("-O", "binary", "$workDir/firmware.elf", outFile)
            }
            val pkgRes = runner.execute(board.platform, objcopy, pkgArgs, workDir)
            if (pkgRes.output.isNotBlank()) logs += pkgRes.output.lines()
            if (pkgRes.exitCode != 0) {
                return OfflineBuildResult.Error("package", "Firmware packaging failed (exit ${pkgRes.exitCode})", logs)
            }
            val bytes = runner.readOutputFile(outFile)
                ?: return OfflineBuildResult.Error("package", "Packaged firmware file was not produced", logs)

            // 6. Memory size check
            onProgress(OfflineBuildProgress(OfflineBuildStage.SIZE_CHECK, 95, "Checking Flash & RAM usage…"))
            val sizeRes = runner.execute(board.platform, sizeBinaryFor(board.platform), listOf("$workDir/firmware.elf"), workDir)
            val memUsage = parseSizeOutput(sizeRes.output, board, bytes.size.toLong())
            logs += "[size] Flash: ${memUsage.flashUsedBytes}/${memUsage.flashMaxBytes} B (${memUsage.flashPercent}%), RAM: ${memUsage.ramUsedBytes}/${memUsage.ramMaxBytes} B (${memUsage.ramPercent}%)"

            onProgress(OfflineBuildProgress(OfflineBuildStage.PACKAGE, 100, "Offline build succeeded (${bytes.size} bytes)"))
            val artifact = FirmwareArtifact(
                boardFqbn = board.id,
                fileName = if (format == OutputFormat.HEX) "firmware.hex" else "firmware.bin",
                bytes = bytes,
            )
            return OfflineBuildResult.Success(artifact, format, memUsage, logs)
        } finally {
            runner.cleanupWorkspace(workDir)
        }
    }

    companion object {
        fun compilerBinaryFor(platform: BoardPlatform): String = when (platform) {
            BoardPlatform.AVR -> "avr-g++"
            BoardPlatform.ESP32 -> "xtensa-esp32-elf-g++"
            BoardPlatform.ESP32S3 -> "xtensa-esp32s3-elf-g++"
            BoardPlatform.ESP32C3 -> "riscv32-esp-elf-g++"
            BoardPlatform.ESP8266 -> "xtensa-lx106-elf-g++"
        }

        fun objcopyBinaryFor(platform: BoardPlatform): String = when (platform) {
            BoardPlatform.AVR -> "avr-objcopy"
            BoardPlatform.ESP32 -> "xtensa-esp32-elf-objcopy"
            BoardPlatform.ESP32S3 -> "xtensa-esp32s3-elf-objcopy"
            BoardPlatform.ESP32C3 -> "riscv32-esp-elf-objcopy"
            BoardPlatform.ESP8266 -> "xtensa-lx106-elf-objcopy"
        }

        fun sizeBinaryFor(platform: BoardPlatform): String = when (platform) {
            BoardPlatform.AVR -> "avr-size"
            BoardPlatform.ESP32 -> "xtensa-esp32-elf-size"
            BoardPlatform.ESP32S3 -> "xtensa-esp32s3-elf-size"
            BoardPlatform.ESP32C3 -> "riscv32-esp-elf-size"
            BoardPlatform.ESP8266 -> "xtensa-lx106-elf-size"
        }

        fun compileArgsFor(board: BoardSpec, sourcePath: String, outputObjPath: String): List<String> = when (board.platform) {
            BoardPlatform.AVR -> listOf(
                "-c", "-Os", "-Wall", "-std=gnu++17", "-fno-exceptions", "-ffunction-sections", "-fdata-sections",
                "-mmcu=${board.build.mcu}",
                "-DF_CPU=${board.build.fCpu}",
                "-DARDUINO=10819",
                sourcePath, "-o", outputObjPath,
            )
            else -> listOf(
                "-c", "-Os", "-Wall", "-std=gnu++17", "-mlongcalls", "-ffunction-sections", "-fdata-sections",
                "-DF_CPU=${board.build.fCpu}",
                "-DARDUINO=10819",
                sourcePath, "-o", outputObjPath,
            )
        }

        fun linkArgsFor(board: BoardSpec, objPath: String, elfPath: String): List<String> = when (board.platform) {
            BoardPlatform.AVR -> listOf("-Os", "-Wl,--gc-sections", "-mmcu=${board.build.mcu}", "-o", elfPath, objPath, "-lm")
            else -> listOf("-Os", "-Wl,--gc-sections", "-o", elfPath, objPath, "-lm")
        }

        /** Parses GNU `size` / `avr-size` Berkeley format output (`text data bss dec hex filename`). */
        fun parseSizeOutput(output: String, board: BoardSpec, fallbackSize: Long): MemoryUsage {
            val nums = output.lines()
                .map { it.trim() }
                .firstOrNull { line -> line.isNotEmpty() && line.first().isDigit() }
                ?.split(Regex("\\s+"))
                ?.mapNotNull { it.toLongOrNull() }
            if (nums != null && nums.size >= 3) {
                val flash = nums[0] + nums[1] // text + data
                val ram = nums[1] + nums[2]   // data + bss
                return MemoryUsage(flash, board.upload.maximumSize, ram, board.memory.ramBytes.toLong())
            }
            return MemoryUsage(fallbackSize, board.upload.maximumSize, 0L, board.memory.ramBytes.toLong())
        }
    }
}
