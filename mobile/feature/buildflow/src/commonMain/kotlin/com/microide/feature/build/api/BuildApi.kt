package com.microide.feature.build.api

/** Build status string mirroring the backend (MI-114): QUEUED / RUNNING / SUCCEEDED / FAILED / CANCELLED. */
data class BuildDto(val id: String, val status: String, val error: String? = null) {
    val isTerminal: Boolean get() = status in TERMINAL
    companion object { private val TERMINAL = setOf("SUCCEEDED", "FAILED", "CANCELLED") }
}

data class BuildLogDto(val seq: Long, val level: String, val message: String)

/** Thrown by a {@link BuildApi} when the backend is unreachable (offline) — drives the Offline UI state. */
class BuildApiUnavailableException(message: String) : RuntimeException(message)

/** Pinned library dependency forwarded in a cloud build request (MI-131 / MI-132). */
data class BuildLockedDependency(
    val libraryId: String,
    val version: String,
    val sha256: String,
)

/**
 * Client contract for the backend Build API (MI-114 / MI-115 / MI-132). The workflow depends only on this,
 * so the transport ([KtorBuildApi] against the live backend, or [InMemoryBuildApi] for offline demos/tests)
 * is swappable.
 */
interface BuildApi {
    suspend fun create(
        boardFqbn: String,
        sourceRef: String,
        idempotencyKey: String?,
        lockedDependencies: List<BuildLockedDependency> = emptyList(),
    ): BuildDto
    suspend fun status(buildId: String): BuildDto
    suspend fun logs(buildId: String): List<BuildLogDto>
    suspend fun cancel(buildId: String)
    suspend fun downloadArtifact(buildId: String): ByteArray

    /**
     * Fetches build logs strictly newer than [lastEventId] (MI-115 resume/de-duplication). Implementations
     * backed by the SSE endpoint override this to send `Last-Event-ID`; the default filters [logs].
     */
    suspend fun logsSince(buildId: String, lastEventId: Long?): List<BuildLogDto> =
        logs(buildId).filter { lastEventId == null || it.seq > lastEventId }
}
