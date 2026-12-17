package com.microide.feature.build.local

import android.content.Context
import android.system.ErrnoException
import android.system.Os
import com.microide.feature.catalog.boards.BoardPlatform
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Installs and locates the offline compilers (offline build spec, Step 1 + Step 3).
 *
 * **Why binaries live in `jniLibs`:** since Android 10 (targetSdk ≥ 29) the W^X policy forbids `exec()` of
 * files the app wrote to its data directory, so `setExecutable(true)` on an extracted `avr-gcc` fails with
 * "Permission denied". The only app-owned location that may be executed is `applicationInfo.nativeLibraryDir`,
 * which the package manager fills from `jniLibs/<abi>/lib*.so`. Each toolchain executable is therefore
 * packaged as e.g. `libavr_gcc.so`, and this manager symlinks it to the path gcc expects
 * (`bin/avr-gcc`, `lib/gcc/avr/7.3.0/cc1plus`, `avr/bin/as`, …). Everything that is *not* executed
 * (headers, libc, ld scripts, the Arduino core) ships as a zip in `assets/toolchains/<id>/package.zip`
 * or is downloaded once into [downloadsDir] ("Option B: download on first launch").
 *
 * Layout per platform id (`avr`, `esp32`, `esp32s3`, `esp32c3`, `esp8266`):
 * ```
 * assets/toolchains/<id>/toolchain.json      ← ToolchainManifest
 * assets/toolchains/<id>/package.zip         ← data files (optional if downloaded)
 * jniLibs/arm64-v8a/lib<id>_*.so            ← static aarch64 executables
 * noBackupFilesDir/toolchains/<id>/          ← installed tree (+ .installed version stamp)
 * ```
 */
class AndroidToolchainManager(
    private val context: Context,
    private val host: BuildHost,
    /** Optional first-launch download URLs of `package.zip` per platform id (Option B). */
    private val downloadUrls: Map<String, String> = emptyMap(),
) : ToolchainProvider {

    private val installRoot = File(context.noBackupFilesDir, "toolchains")
    private val downloadsDir = File(context.noBackupFilesDir, "toolchain-downloads")
    private val nativeLibDir = File(context.applicationInfo.nativeLibraryDir)

    override fun isAvailable(platform: BoardPlatform): Boolean =
        manifestText(platform.toolchainId) != null &&
            (isInstalled(platform.toolchainId) || hasAsset("toolchains/${platform.toolchainId}/package.zip") ||
                File(downloadsDir, "${platform.toolchainId}.zip").isFile || downloadUrls.containsKey(platform.toolchainId))

    override suspend fun ensureInstalled(platform: BoardPlatform, onProgress: (String) -> Unit): ToolchainResult =
        withContext(Dispatchers.IO) {
            val id = platform.toolchainId
            val manifestText = manifestText(id) ?: return@withContext ToolchainResult.Missing(
                platform,
                "Offline compiler for ${platform.displayName} is not bundled in this build " +
                    "(missing assets/toolchains/$id/toolchain.json). See docs/OFFLINE_TOOLCHAIN.md.",
            )
            val manifest = try {
                ToolchainManifest.parse(manifestText)
            } catch (e: Exception) {
                return@withContext ToolchainResult.Failed(platform, "Invalid toolchain.json for $id: ${e.message}")
            }

            val missingBinaries = manifest.executables.values.filterNot { File(nativeLibDir, it).isFile }
            if (missingBinaries.isNotEmpty()) {
                return@withContext ToolchainResult.Missing(
                    platform,
                    "Toolchain executables are not packaged in the APK (jniLibs/arm64-v8a): " +
                        missingBinaries.take(5).joinToString() + if (missingBinaries.size > 5) " …" else "",
                )
            }

            val root = File(installRoot, id)
            try {
                if (!isInstalled(id) || stamp(id) != manifest.version) {
                    onProgress("Installing ${platform.displayName} toolchain ${manifest.version} (one time)…")
                    root.deleteRecursively()
                    root.mkdirs()
                    val zip = openPackage(id, manifest, onProgress) ?: return@withContext ToolchainResult.Missing(
                        platform,
                        "Toolchain data package for $id is neither bundled nor downloadable.",
                    )
                    zip.use { unzip(it, root) }
                    File(root, STAMP).writeText(manifest.version)
                }
                // Symlinks are cheap; refresh every time because nativeLibraryDir changes on app updates.
                linkExecutables(root, manifest)
            } catch (e: IOException) {
                root.deleteRecursively()
                return@withContext ToolchainResult.Failed(platform, "Toolchain install failed: ${e.message}")
            }

            val toolchain = InstalledToolchain(
                platform = platform,
                version = manifest.version,
                root = root.absolutePath,
                tools = manifest.tools.mapValues { (_, rel) -> File(root, rel).absolutePath },
                env = manifest.resolveEnv(root.absolutePath) +
                    ("PATH" to (File(root, "bin").absolutePath + ":" + (System.getenv("PATH") ?: "/system/bin"))),
                coreDir = File(root, manifest.core).absolutePath,
                sdkDir = manifest.sdk?.let { File(root, it).absolutePath },
                features = manifest.features.toSet(),
            )

            val probe = host.exec(ToolInvocation(toolchain.tool("gcc"), listOf("--version"), root.absolutePath, toolchain.env, 20_000))
            if (!probe.ok) {
                return@withContext ToolchainResult.Failed(
                    platform,
                    "Compiler does not run on this device (exit ${probe.exitCode}): ${probe.output.take(300)}",
                )
            }
            ToolchainResult.Ready(toolchain)
        }

    /**
     * Downloads `package.zip` for [platform] ahead of time (e.g. from a settings screen on Wi-Fi) or on first
     * use. Only HTTPS URLs are accepted, an interrupted download resumes from the `.part` file, and the result
     * is kept only when its SHA-256 matches the bundled manifest's `packageSha256`.
     */
    suspend fun download(platform: BoardPlatform, onProgress: (Long, Long) -> Unit = { _, _ -> }): DownloadResult =
        withContext(Dispatchers.IO) {
            val id = platform.toolchainId
            val url = downloadUrls[id] ?: return@withContext DownloadResult.Failed("No download URL configured for $id")
            if (!url.startsWith("https://")) return@withContext DownloadResult.Failed("Refusing non-HTTPS toolchain URL")
            val manifest = manifestText(id)?.let { runCatching { ToolchainManifest.parse(it) }.getOrNull() }
                ?: return@withContext DownloadResult.Failed("Toolchain manifest for $id is not bundled")
            downloadsDir.mkdirs()
            val target = File(downloadsDir, "$id.zip")
            val partial = File(downloadsDir, "$id.zip.part")
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                val already = if (partial.isFile) partial.length() else 0L
                if (already > 0) connection.setRequestProperty("Range", "bytes=$already-")
                val code = connection.responseCode
                val resume = code == HttpURLConnection.HTTP_PARTIAL && already > 0
                if (code !in 200..299) return@withContext DownloadResult.Failed("HTTP $code while downloading $id")
                val total = connection.contentLengthLong.let { if (it > 0 && resume) it + already else it }
                connection.inputStream.use { input ->
                    java.io.FileOutputStream(partial, resume).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var read = if (resume) already else 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            read += n
                            onProgress(read, total)
                        }
                    }
                }
                val actual = sha256Hex(partial)
                if (!manifest.acceptsPackage(actual)) {
                    partial.delete()
                    return@withContext DownloadResult.Failed(
                        "Checksum mismatch for $id package (expected ${manifest.packageSha256}, got $actual)",
                    )
                }
                target.delete()
                if (!partial.renameTo(target)) return@withContext DownloadResult.Failed("Could not store $id package")
                DownloadResult.Ok(target.length())
            } catch (e: IOException) {
                DownloadResult.Failed("Download of $id failed: ${e.message} (it will resume next time)")
            } finally {
                connection.disconnect()
            }
        }

    sealed interface DownloadResult {
        data class Ok(val bytes: Long) : DownloadResult
        data class Failed(val message: String) : DownloadResult
    }

    private fun isInstalled(id: String) = File(File(installRoot, id), STAMP).isFile
    private fun stamp(id: String) = File(File(installRoot, id), STAMP).takeIf { it.isFile }?.readText()?.trim()

    private fun manifestText(id: String): String? =
        runCatching { context.assets.open("toolchains/$id/toolchain.json").bufferedReader().use { it.readText() } }.getOrNull()

    private fun hasAsset(path: String): Boolean =
        runCatching { context.assets.open(path).close(); true }.getOrDefault(false)

    private suspend fun openPackage(id: String, manifest: ToolchainManifest, onProgress: (String) -> Unit): InputStream? {
        runCatching { return context.assets.open("toolchains/$id/package.zip") }
        val downloaded = File(downloadsDir, "$id.zip")
        if (downloaded.isFile && !manifest.acceptsPackage(sha256Hex(downloaded))) {
            // Stale package from an older app version (or tampered with): fetch it again.
            downloaded.delete()
        }
        if (!downloaded.isFile && downloadUrls.containsKey(id)) {
            onProgress("Downloading $id toolchain package (first use only)…")
            val platform = BoardPlatform.entries.first { it.toolchainId == id }
            var lastMb = -1L
            val result = download(platform) { read, total ->
                val mb = read shr 20
                if (mb != lastMb && mb % 4 == 0L) {
                    lastMb = mb
                    onProgress(if (total > 0) "Downloaded $mb/${total shr 20} MB" else "Downloaded $mb MB")
                }
            }
            if (result is DownloadResult.Failed) onProgress(result.message)
        }
        return downloaded.takeIf { it.isFile }?.inputStream()
    }

    private fun sha256Hex(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun unzip(input: InputStream, root: File) {
        val canonicalRoot = root.canonicalPath + File.separator
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val out = File(root, entry.name)
                if (!out.canonicalPath.startsWith(canonicalRoot)) throw IOException("blocked zip entry ${entry.name}")
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zip.copyTo(it) }
                }
            }
        }
    }

    private fun linkExecutables(root: File, manifest: ToolchainManifest) {
        for ((relative, soName) in manifest.executables) {
            val link = File(root, relative)
            link.parentFile?.mkdirs()
            if (link.exists() || isSymlink(link)) link.delete()
            try {
                Os.symlink(File(nativeLibDir, soName).absolutePath, link.absolutePath)
            } catch (e: ErrnoException) {
                throw IOException("symlink $relative → $soName failed: ${e.message}", e)
            }
        }
    }

    private fun isSymlink(file: File): Boolean = runCatching { file.canonicalPath != file.absolutePath }.getOrDefault(false)

    private companion object {
        const val STAMP = ".installed"
    }
}
