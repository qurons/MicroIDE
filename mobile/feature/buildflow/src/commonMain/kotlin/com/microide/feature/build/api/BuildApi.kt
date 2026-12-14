package com.microide.feature.build.api

/** Build status string mirroring the backend (MI-114): QUEUED / RUNNING / SUCCEEDED / FAILED / CANCELLED. */
data class BuildDto(val id: String, val status: String, val error: String? = null) {
    val isTerminal: Boolean get() = status in TERMINAL
    companion object { private val TERMINAL = setOf("SUCCEEDED", "FAILED", "CANCELLED") }
}

data class BuildLogDto(val seq: Long, val level: String, val message: String)

/** Thrown by a {@link BuildApi} when the backend is unreachable (offline) — drives the Offline UI state. */
class BuildApiUnavailableException(message: String) : RuntimeException(message)

/**
 * Client contract for the backend Build API (MI-114). The workflow depends only on this, so the transport
 * (real Ktor HTTP client, or the in-memory demo used in this PoC / tests) is swappable. The HTTP implementation
 * is the deferred piece (docs/notes/MI-118-build-workflow.md).
 */
interface BuildApi {
    suspend fun create(boardFqbn: String, sourceRef: String, idempotencyKey: String?): BuildDto
    suspend fun status(buildId: String): BuildDto
    suspend fun logs(buildId: String): List<BuildLogDto>
    suspend fun cancel(buildId: String)
    suspend fun downloadArtifact(buildId: String): ByteArray
}
