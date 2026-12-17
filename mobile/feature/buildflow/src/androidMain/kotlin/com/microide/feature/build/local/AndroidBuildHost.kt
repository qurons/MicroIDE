package com.microide.feature.build.local

import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * Android [BuildHost]: `java.io` file access and `ProcessBuilder` execution of the toolchain binaries.
 * Compiler processes are killed when the build coroutine is cancelled or [ToolInvocation.timeoutMs] passes.
 *
 * [tmpDir] becomes `TMPDIR` for every tool — gcc writes temporary files there and Android has no `/tmp`.
 */
class AndroidBuildHost(private val tmpDir: File) : BuildHost {

    override fun exists(path: String) = File(path).exists()
    override fun isDirectory(path: String) = File(path).isDirectory
    override fun list(path: String): List<String> = File(path).list()?.toList().orEmpty()
    override fun readText(path: String): String? = File(path).takeIf { it.isFile }?.readText()
    override fun readBytes(path: String): ByteArray? = File(path).takeIf { it.isFile }?.readBytes()

    override fun writeText(path: String, text: String) = writeBytes(path, text.encodeToByteArray())

    override fun writeBytes(path: String, bytes: ByteArray) {
        val target = File(path)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, ".${target.name}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }

    override fun mkdirs(path: String) {
        File(path).mkdirs()
    }

    override fun deleteRecursively(path: String) {
        File(path).deleteRecursively()
    }

    override fun lastModified(path: String): Long = File(path).lastModified()

    override suspend fun exec(invocation: ToolInvocation): ExecResult = withContext(Dispatchers.IO) {
        tmpDir.mkdirs()
        val process = ProcessBuilder(listOf(invocation.executable) + invocation.args)
            .directory(File(invocation.workingDir).also { it.mkdirs() })
            .redirectErrorStream(true)
            .apply {
                environment()["TMPDIR"] = tmpDir.absolutePath
                environment().putAll(invocation.env)
            }
            .start()
        try {
            val output = async { process.inputStream.bufferedReader().use { it.readText() } }
            val finished = runInterruptible { process.waitFor(invocation.timeoutMs, TimeUnit.MILLISECONDS) }
            if (!finished) {
                process.destroyForcibly()
                ExecResult(-1, output.await() + "\n[timeout after ${invocation.timeoutMs / 1000}s] ${File(invocation.executable).name}")
            } else {
                ExecResult(process.exitValue(), output.await())
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    override fun md5(bytes: ByteArray): ByteArray = MessageDigest.getInstance("MD5").digest(bytes)
    override fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
}
