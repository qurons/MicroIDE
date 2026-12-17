package com.microide.feature.build.local

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * `toolchain.json` shipped at the root of every toolchain package (see docs/OFFLINE_TOOLCHAIN.md).
 *
 * ```json
 * {
 *   "platform": "avr",
 *   "version": "avr-gcc-7.3.0-static+arduino-avr-1.8.6",
 *   "core": "hardware/arduino-avr",
 *   "sdk": null,
 *   "tools": { "gcc": "bin/avr-gcc", "g++": "bin/avr-g++", "ar": "bin/avr-ar", "objcopy": "bin/avr-objcopy", "size": "bin/avr-size" },
 *   "executables": { "bin/avr-gcc": "libavr_gcc.so", "lib/gcc/avr/7.3.0/cc1plus": "libavr_cc1plus.so", "avr/bin/as": "libavr_as.so" },
 *   "env": { "GCC_EXEC_PREFIX": "${ROOT}/lib/gcc/" },
 *   "features": []
 * }
 * ```
 *
 * `executables` maps a path inside the package to the file name of the binary packaged in the APK's
 * `jniLibs/arm64-v8a/` (Android only allows executing files from the app's native library directory,
 * so binaries are shipped as `lib*.so` and symlinked into place at install time).
 */
@Serializable
data class ToolchainManifest(
    val platform: String,
    val version: String,
    val core: String,
    val sdk: String? = null,
    val tools: Map<String, String>,
    val executables: Map<String, String> = emptyMap(),
    val env: Map<String, String> = emptyMap(),
    val features: List<String> = emptyList(),
) {
    fun resolveEnv(root: String): Map<String, String> = env.mapValues { (_, v) -> v.replace("\${ROOT}", root) }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String): ToolchainManifest = json.decodeFromString(serializer(), text)
    }
}
