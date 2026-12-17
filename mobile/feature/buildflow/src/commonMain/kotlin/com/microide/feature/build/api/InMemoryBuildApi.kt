package com.microide.feature.build.api

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * In-memory stand-in for the backend Build API (MI-114) so the build workflow is runnable in the app and tests
 * without a server. Each {@link #status} call advances the build QUEUED → RUNNING → SUCCEEDED and produces a
 * small firmware artifact. Production replaces this with a Ktor HTTP client against MI-114
 * (docs/notes/MI-118-build-workflow.md).
 */
class InMemoryBuildApi(
    private val artifactBytes: ByteArray = ByteArray(2048) { (it % 256).toByte() },
    private val failWith: String? = null,
) : BuildApi {

    private val builds = MutableStateFlow<Map<String, Int>>(emptyMap()) // id -> poll count
    private var nextId = 0

    override suspend fun uploadSource(zipBytes: ByteArray): SourceSnapshotDto {
        val id = ++nextId
        return SourceSnapshotDto(
            sourceRef = "sources/local-$id.zip",
            sizeBytes = zipBytes.size.toLong(),
            sha256 = Sha256Digest.hex(zipBytes),
        )
    }

    override suspend fun create(
        boardFqbn: String,
        sourceRef: String,
        idempotencyKey: String?,
        lockedDependencies: List<BuildLockedDependency>,
    ): BuildDto {
        val id = "local-build-${++nextId}"
        builds.value = builds.value + (id to 0)
        return BuildDto(id, "QUEUED")
    }

    override suspend fun status(buildId: String): BuildDto {
        val count = (builds.value[buildId] ?: 0) + 1
        builds.value = builds.value + (buildId to count)
        return when {
            failWith != null -> BuildDto(buildId, "FAILED", failWith)
            count <= 1 -> BuildDto(buildId, "QUEUED")
            count == 2 -> BuildDto(buildId, "RUNNING")
            else -> BuildDto(buildId, "SUCCEEDED")
        }
    }

    override suspend fun logs(buildId: String): List<BuildLogDto> = listOf(
        BuildLogDto(0, "INFO", "compiling $buildId"),
        BuildLogDto(1, "INFO", "Sketch uses 2048 bytes"),
    )

    override suspend fun cancel(buildId: String) {
        builds.value = builds.value + (buildId to -1)
    }

    override suspend fun downloadArtifact(buildId: String): ByteArray = artifactBytes
}
