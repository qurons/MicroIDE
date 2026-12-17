package com.microide.feature.build.local

import com.microide.feature.catalog.boards.BoardPlatform

/**
 * Platform services the offline build needs (offline build spec, Step 3 "Toolchain execution"): a scratch
 * file system and process execution. Android implements it with `java.io` + `ProcessBuilder`
 * ([com.microide.feature.build.local.AndroidBuildHost]); unit tests use an in-memory fake, so the whole
 * orchestration (preprocess → compile → archive → link → package → size) is tested without a compiler.
 *
 * All paths are absolute, `/`-separated.
 */
interface BuildHost {
    fun exists(path: String): Boolean
    fun isDirectory(path: String): Boolean

    /** Child names of a directory (not paths), empty when missing. */
    fun list(path: String): List<String>
    fun readText(path: String): String?
    fun readBytes(path: String): ByteArray?
    fun writeText(path: String, text: String)
    fun writeBytes(path: String, bytes: ByteArray)
    fun mkdirs(path: String)
    fun deleteRecursively(path: String)

    /** Modification time in ms, 0 when missing. */
    fun lastModified(path: String): Long

    suspend fun exec(invocation: ToolInvocation): ExecResult

    fun md5(bytes: ByteArray): ByteArray
    fun sha256(bytes: ByteArray): ByteArray
}

data class ToolInvocation(
    val executable: String,
    val args: List<String>,
    val workingDir: String,
    val env: Map<String, String> = emptyMap(),
    val timeoutMs: Long = 180_000,
)

data class ExecResult(val exitCode: Int, val output: String) {
    val ok: Boolean get() = exitCode == 0
}

/**
 * An installed, runnable toolchain for one [BoardPlatform] (see `docs/OFFLINE_TOOLCHAIN.md`):
 * - [root]: extracted package root (gcc internals, binutils, libc, core).
 * - [tools]: tool name (`gcc`, `g++`, `ar`, `objcopy`, `size`) → absolute executable path.
 * - [env]: environment for every invocation (`GCC_EXEC_PREFIX` …).
 * - [coreDir]: Arduino core package (`cores/`, `variants/`, `libraries/`, `tools/partitions`).
 * - [sdkDir]: ESP32 only — `esp32-arduino-libs/<mcu>` (precompiled ESP-IDF, `flags/`, `bin/`).
 */
data class InstalledToolchain(
    val platform: BoardPlatform,
    val version: String,
    val root: String,
    val tools: Map<String, String>,
    val env: Map<String, String>,
    val coreDir: String,
    val sdkDir: String? = null,
    /** Optional capabilities, e.g. `lto` when the gcc build can load its LTO plugin. */
    val features: Set<String> = emptySet(),
) {
    fun tool(name: String): String = tools[name] ?: error("toolchain ${platform.toolchainId} has no '$name'")
}

/** Locates / installs toolchains. Android: [com.microide.feature.build.local.AndroidToolchainManager]. */
interface ToolchainProvider {
    /** True when the platform's toolchain package is present (bundled or already downloaded). */
    fun isAvailable(platform: BoardPlatform): Boolean

    /** Extracts / links the toolchain if needed and returns it, or a human-readable failure. */
    suspend fun ensureInstalled(platform: BoardPlatform, onProgress: (String) -> Unit = {}): ToolchainResult
}

sealed interface ToolchainResult {
    data class Ready(val toolchain: InstalledToolchain) : ToolchainResult
    data class Missing(val platform: BoardPlatform, val message: String) : ToolchainResult
    data class Failed(val platform: BoardPlatform, val message: String) : ToolchainResult
}
