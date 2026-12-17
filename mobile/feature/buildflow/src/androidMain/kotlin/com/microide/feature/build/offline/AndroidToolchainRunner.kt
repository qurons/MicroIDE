package com.microide.feature.build.offline

import android.content.Context
import android.util.Log
import com.microide.feature.catalog.BoardPlatform
import java.io.File

/**
 * Android [ToolchainRunner] (Task 1):
 * - Searches `context.applicationInfo.nativeLibraryDir` FIRST (for Android 10+ W^X-compliant `lib<tool>.so`
 *   binaries packaged in `jniLibs/arm64-v8a/`)
 * - Falls back to `context.noBackupFilesDir/toolchain/<platform>/bin/<binary>` (extracting from
 *   `assets/toolchain/<platform>` if bundled and marking executable).
 */
class AndroidToolchainRunner(private val context: Context) : ToolchainRunner {

    private val workRoot: File get() = File(context.noBackupFilesDir, "toolchain")
    private val buildRoot: File get() = File(context.cacheDir, "microide-offline-builds")

    override fun inspectToolchain(platform: BoardPlatform): ToolchainStatus {
        val primaryBinary = OfflineBuildOrchestrator.compilerBinaryFor(platform)
        val resolved = resolveBinary(platform, primaryBinary)
            ?: return ToolchainStatus(platform, available = false)

        val check = runCatching {
            val res = executeAbsolute(resolved, listOf("--version"), workRoot.apply { mkdirs() }, platform)
            if (res.exitCode == 0) res.output.lines().firstOrNull()?.trim() else null
        }.getOrNull()

        return ToolchainStatus(
            platform = platform,
            available = check != null,
            binaryPath = resolved.absolutePath,
            versionSummary = check,
        )
    }

    override fun prepareBuildWorkspace(buildId: String, files: Map<String, String>): String {
        val dir = File(buildRoot, "$buildId-${System.currentTimeMillis()}").apply { mkdirs() }
        files.forEach { (name, content) ->
            val safeName = name.substringAfterLast('/').ifBlank { "sketch.cpp" }
            File(dir, safeName).writeText(content)
        }
        return dir.absolutePath
    }

    override fun execute(platform: BoardPlatform, binary: String, args: List<String>, workingDir: String): ProcessOutcome {
        val resolved = resolveBinary(platform, binary)
            ?: return ProcessOutcome(127, "Binary not found: $binary")
        return executeAbsolute(resolved, args, File(workingDir), platform)
    }

    override fun readOutputFile(path: String): ByteArray? =
        File(path).takeIf { it.isFile }?.readBytes()

    override fun cleanupWorkspace(workingDir: String) {
        runCatching { File(workingDir).deleteRecursively() }
    }

    private fun resolveBinary(platform: BoardPlatform, binary: String): File? {
        // 1. Android 10+ W^X-safe jniLibs execution path: lib<sanitized>.so
        val nativeLibDir = context.applicationInfo.nativeLibraryDir?.let(::File)
        val soName = "lib${binary.replace('-', '_').replace('+', 'p')}.so"
        val jniCandidate = nativeLibDir?.let { File(it, soName) }
        if (jniCandidate != null && jniCandidate.isFile && jniCandidate.canExecute()) {
            return jniCandidate
        }

        // 2. Extracted toolchain directory under noBackupFilesDir
        val extracted = File(workRoot, "${platform.toolchainId}/bin/$binary")
        if (extracted.isFile) {
            extracted.setExecutable(true, false)
            if (extracted.canExecute()) return extracted
        }

        // 3. Lazy asset extraction if assets/toolchain/<platform>/bin/<binary> is bundled
        val assetPath = "toolchain/${platform.toolchainId}/bin/$binary"
        val extractedFromAsset = runCatching {
            context.assets.open(assetPath).use { input ->
                extracted.parentFile?.mkdirs()
                extracted.outputStream().use { output -> input.copyTo(output) }
                extracted.setExecutable(true, false)
                extracted
            }
        }.getOrNull()
        if (extractedFromAsset != null && extractedFromAsset.canExecute()) {
            return extractedFromAsset
        }

        return null
    }

    private fun executeAbsolute(binary: File, args: List<String>, workingDir: File, platform: BoardPlatform): ProcessOutcome {
        val binDir = File(workRoot, "${platform.toolchainId}/bin").absolutePath
        val libDir = File(workRoot, "${platform.toolchainId}/lib").absolutePath
        val pb = ProcessBuilder(listOf(binary.absolutePath) + args)
            .directory(workingDir)
            .redirectErrorStream(true)
        pb.environment().apply {
            put("PATH", "$binDir:${get("PATH") ?: ""}")
            put("LD_LIBRARY_PATH", "$libDir:${context.applicationInfo.nativeLibraryDir ?: ""}")
        }
        Log.d("MICROIDE_BUILD", "Exec: ${binary.name} ${args.joinToString(" ")}")
        val process = pb.start()
        val output = process.inputStream.bufferedReader().readText()
        val exit = process.waitFor()
        return ProcessOutcome(exit, output)
    }
}
