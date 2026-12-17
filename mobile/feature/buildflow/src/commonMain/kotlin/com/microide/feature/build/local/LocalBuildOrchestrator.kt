package com.microide.feature.build.local

import com.microide.feature.build.workflow.BuildEngine
import com.microide.feature.build.workflow.BuildRequest
import com.microide.feature.build.workflow.BuildWorkflowState
import com.microide.feature.catalog.boards.BoardDefinitions
import com.microide.feature.catalog.boards.BoardPlatform
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * On-device build engine (offline build spec, Task 1 / Step 2 "Build Orchestrator"). Replaces the cloud
 * build: no network is used at any stage.
 *
 * ```
 * PREPROCESS  .ino → sketch.ino.cpp (+ prototypes, #line)          [SketchPreprocessor]
 * TOOLCHAIN   extract/link avr-gcc or xtensa/riscv gcc on first use [ToolchainProvider]
 * COMPILE     sketch, libraries, core (core.a cached per board)     [BuildRecipe]
 * LINK        firmware.elf
 * PACKAGE     AVR → Intel HEX; ESP32 → bootloader + partitions + boot_app0 + app (elf2image in Kotlin)
 * SIZE        flash/RAM usage, fails when the sketch does not fit
 * ```
 *
 * The result is a [com.microide.feature.usb.upload.FirmwareArtifact] ready for the USB uploaders.
 */
class LocalBuildOrchestrator(
    private val host: BuildHost,
    private val toolchains: ToolchainProvider,
    /** Scratch directory for builds (Android: `cacheDir/builds`). */
    private val buildRoot: String,
    /** Persistent cache for compiled cores (Android: `noBackupFilesDir/core-cache`). */
    private val cacheRoot: String,
    /** Current project sources, read at build time (saved editor buffers). */
    private val sources: suspend () -> List<SketchSource>,
    /** Extra library roots searched before the core's bundled libraries (e.g. `<workspace>/libraries`). */
    private val userLibraryRoots: () -> List<String> = { emptyList() },
) : BuildEngine {

    private val _state = MutableStateFlow<BuildWorkflowState>(BuildWorkflowState.Idle)
    override val state: StateFlow<BuildWorkflowState> = _state.asStateFlow()
    override val isOffline: Boolean = true

    private val logs = ArrayList<String>()
    private var buildId = ""

    override suspend fun build(request: BuildRequest) {
        logs.clear()
        buildId = "local-${request.boardFqbn.substringAfterLast(':')}"
        _state.value = BuildWorkflowState.Submitting
        try {
            run(request)
        } catch (e: CancellationException) {
            _state.value = BuildWorkflowState.Cancelled(buildId)
            throw e
        } catch (e: BuildFailure) {
            _state.value = BuildWorkflowState.Failed(buildId, logs + "[${e.stage}] build failed" + e.log.lines().filter { it.isNotBlank() }.take(MAX_ERROR_LINES))
        } catch (e: Exception) {
            _state.value = BuildWorkflowState.Failed(buildId, logs + "[internal] ${e::class.simpleName}: ${e.message}")
        }
    }

    override suspend fun cancel() {
        // Cancellation is cooperative: the caller cancels the coroutine running build(); the host kills the
        // running compiler process. The state is updated in build()'s CancellationException handler.
    }

    private suspend fun run(request: BuildRequest) {
        val board = BoardDefinitions.find(request.boardFqbn)
            ?: throw BuildFailure("board", "${request.boardFqbn} is not available for offline builds")
        val options = board.options.associate { it.id to it.defaultValue } + request.boardOptions

        stage("Preprocess", 2, "Preprocessing sketch for ${board.name}")
        val sketch = SketchPreprocessor.process(sources())
        if (sketch.mergedCpp.isEmpty() && sketch.extraSources.isEmpty()) {
            throw BuildFailure("preprocess", "No .ino / .cpp files found in the project")
        }
        if (sketch.prototypes.isNotEmpty()) log("Generated ${sketch.prototypes.size} function prototype(s)")

        stage("Toolchain", 5, "Preparing ${board.platform.toolchainId} toolchain")
        val toolchain = when (val result = toolchains.ensureInstalled(board.platform) { log(it) }) {
            is ToolchainResult.Ready -> result.toolchain
            is ToolchainResult.Missing -> throw BuildFailure("toolchain", result.message)
            is ToolchainResult.Failed -> throw BuildFailure("toolchain", result.message)
        }
        log("Toolchain ${toolchain.version}")

        val recipe: BuildRecipe = when (board.platform) {
            BoardPlatform.AVR -> AvrRecipe(board, toolchain)
            BoardPlatform.ESP32, BoardPlatform.ESP32S3, BoardPlatform.ESP32C3 ->
                Esp32Recipe(board, toolchain, options, host::md5, host::sha256)
            BoardPlatform.ESP8266 -> throw BuildFailure(
                "board",
                "ESP8266 offline packaging (elf2bin) is not implemented yet — use the cloud build for ${board.name}",
            )
        }

        val buildDir = "$buildRoot/${board.fqbn.replace(':', '_')}"
        val sketchDir = "$buildDir/sketch"
        host.deleteRecursively(sketchDir)
        host.mkdirs(sketchDir)
        recipe.prepare(host, buildDir)

        // Write sketch sources preserving their relative layout so `#include "pins.h"` resolves.
        val mainDir = (sources().firstOrNull { it.extension == "ino" }?.path?.substringBeforeLast('/', "") ?: "")
        val sketchMainDir = if (mainDir.isEmpty()) sketchDir else "$sketchDir/$mainDir"
        (sketch.headers + sketch.extraSources).forEach { host.writeText("$sketchDir/${it.path}", it.content) }
        val sketchFiles = buildList {
            if (sketch.mergedCpp.isNotEmpty()) {
                val merged = "$sketchMainDir/sketch.ino.cpp"
                host.writeText(merged, sketch.mergedCpp)
                add(merged)
            }
            sketch.extraSources.forEach { add("$sketchDir/${it.path}") }
        }

        val libraries = LibraryResolver(host, userLibraryRoots() + recipe.libraryRoots).resolve(sketch.includes)
        if (libraries.isNotEmpty()) log("Using libraries: ${libraries.joinToString { it.name }}")
        val includeDirs = listOf(sketchMainDir, sketchDir) + libraries.map { it.includeDir }

        // --- compile sketch -------------------------------------------------------------------------
        val objects = ArrayList<String>()
        val libSources = libraries.flatMap { lib -> lib.sources.map { lib to it } }
        val totalUnits = (sketchFiles.size + libSources.size).coerceAtLeast(1)
        var done = 0
        for (source in sketchFiles) {
            val obj = "$buildDir/obj/sketch/${source.substringAfterLast('/')}.o"
            compile(recipe, source, obj, includeDirs, buildDir)
            objects += obj
            done++
            stage("Compile", 10 + done * 40 / totalUnits, "Compiled ${source.substringAfterLast('/')}")
        }
        // --- compile libraries (incremental by mtime) ------------------------------------------------
        for ((lib, source) in libSources) {
            val obj = "$buildDir/obj/libs/${lib.name}/${source.removePrefix(lib.root).trimStart('/').replace('/', '_')}.o"
            if (host.lastModified(obj) < host.lastModified(source) || !host.exists(obj)) {
                compile(recipe, source, obj, includeDirs, buildDir)
            }
            objects += obj
            done++
            stage("Compile", 10 + done * 40 / totalUnits, "Compiled ${lib.name}/${source.substringAfterLast('/')}")
        }

        // --- core.a (cached per board/options/toolchain) --------------------------------------------
        val coreArchive = "$cacheRoot/core/${recipe.coreCacheKey}/core.a"
        if (!host.exists(coreArchive)) {
            stage("Core", 52, "Compiling Arduino core (first build for this board takes a few minutes)")
            val coreSources = walk(recipe.coreSourceDir) + walk(recipe.variantDir, recursive = false)
            val coreObjDir = "$cacheRoot/core/${recipe.coreCacheKey}/obj"
            val coreObjects = coreSources.mapIndexed { index, source ->
                val obj = "$coreObjDir/${source.removePrefix(recipe.coreSourceDir).removePrefix(recipe.variantDir).trimStart('/').replace('/', '_')}.o"
                compile(recipe, source, obj, emptyList(), buildDir)
                stage("Core", 52 + (index + 1) * 25 / coreSources.size.coerceAtLeast(1), "Core: ${source.substringAfterLast('/')}")
                obj
            }
            exec("archive", recipe.archive(coreArchive, coreObjects, buildDir))
        } else {
            log("Using cached core for ${board.name}")
        }

        // --- link / package / size -----------------------------------------------------------------
        stage("Link", 80, "Linking firmware.elf")
        val elf = "$buildDir/sketch.elf"
        exec("link", recipe.link(objects, coreArchive, elf, buildDir))

        stage("Package", 90, "Generating ${if (board.platform == BoardPlatform.AVR) "HEX" else "BIN images"}")
        val artifact = recipe.pack(host, elf, buildDir)

        stage("Size", 96, "Checking memory usage")
        val sizeOutput = exec("size", recipe.size(elf, buildDir))
        val usage = recipe.parseSize(sizeOutput, artifact.bytes.size.toLong())
        val summary = "Flash ${usage.flashUsed}/${usage.flashMax} B (${usage.flashPercent}%) · RAM ${usage.ramUsed}/${usage.ramMax} B (${usage.ramPercent}%)"
        log(summary)
        if (usage.flashUsed > usage.flashMax) throw BuildFailure("size", "Sketch too big: $summary")
        if (usage.ramUsed > usage.ramMax) throw BuildFailure("size", "Not enough memory: $summary")

        _state.value = BuildWorkflowState.Succeeded(
            buildId = buildId,
            artifactSize = artifact.sizeBytes,
            uploadPlan = "Offline build · ${artifact.protocol?.displayName ?: "USB"} @ ${artifact.uploadSpeed ?: "-"} baud",
            artifact = artifact,
            memorySummary = summary,
            logs = logs.toList(),
        )
    }

    private suspend fun compile(recipe: BuildRecipe, source: String, obj: String, includeDirs: List<String>, workDir: String) {
        host.mkdirs(obj.substringBeforeLast('/'))
        exec("compile", recipe.compile(source, obj, includeDirs, workDir))
    }

    private suspend fun exec(stage: String, invocation: ToolInvocation): String {
        val result = host.exec(invocation)
        if (!result.ok) throw BuildFailure(stage, result.output.ifBlank { "${invocation.executable} exited with ${result.exitCode}" })
        result.output.lines().filter { it.contains("warning:") }.take(5).forEach { log(it) }
        return result.output
    }

    private fun walk(dir: String, recursive: Boolean = true): List<String> =
        host.list(dir).sorted().flatMap { name ->
            val path = "$dir/$name"
            when {
                host.isDirectory(path) -> if (recursive) walk(path, true) else emptyList()
                sourceKind(name) != null -> listOf(path)
                else -> emptyList()
            }
        }

    private fun log(line: String) {
        logs += line
    }

    private fun stage(name: String, percent: Int, message: String) {
        log("[$name] $message")
        _state.value = BuildWorkflowState.Running(buildId, logs.toList(), stage = name, percent = percent.coerceIn(0, 100))
    }

    private companion object {
        const val MAX_ERROR_LINES = 60
    }
}
