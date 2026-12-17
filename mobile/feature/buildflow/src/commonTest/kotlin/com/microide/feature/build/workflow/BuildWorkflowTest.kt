package com.microide.feature.build.workflow

import com.microide.feature.build.api.BuildApi
import com.microide.feature.build.api.BuildApiHttpException
import com.microide.feature.build.api.BuildApiUnavailableException
import com.microide.feature.build.api.BuildDto
import com.microide.feature.build.api.BuildLockedDependency
import com.microide.feature.build.api.BuildLogDto
import com.microide.feature.build.api.SourceSnapshotDto
import com.microide.feature.usb.upload.EspSerialUploader
import com.microide.feature.usb.upload.Stk500Uploader
import com.microide.feature.usb.upload.UploaderRegistry
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BuildWorkflowTest {

    private fun registry() = UploaderRegistry(listOf(EspSerialUploader(), Stk500Uploader()))

    private class ScriptedBuildApi(
        private val create: BuildDto,
        private val statuses: List<BuildDto>,
        private val logs: List<BuildLogDto>,
        private val artifact: ByteArray,
        private val createFails: Boolean = false,
        private val createHttpError: Int? = null,
    ) : BuildApi {
        private var i = 0
        var lastLockedDependencies: List<BuildLockedDependency> = emptyList()
        var lastSourceRef: String? = null
        var uploadedZipSize: Int = 0

        override suspend fun uploadSource(zipBytes: ByteArray): SourceSnapshotDto {
            uploadedZipSize = zipBytes.size
            return SourceSnapshotDto("sources/uploaded-1.zip", zipBytes.size.toLong(), "sha-zip")
        }

        override suspend fun create(
            boardFqbn: String,
            sourceRef: String,
            idempotencyKey: String?,
            lockedDependencies: List<BuildLockedDependency>,
        ): BuildDto {
            if (createHttpError != null) throw BuildApiHttpException(createHttpError, "unauthorized")
            if (createFails) throw BuildApiUnavailableException("no network")
            lastSourceRef = sourceRef
            lastLockedDependencies = lockedDependencies
            return create
        }

        override suspend fun status(buildId: String): BuildDto = statuses.getOrElse(i++) { statuses.last() }
        override suspend fun logs(buildId: String): List<BuildLogDto> = logs
        override suspend fun cancel(buildId: String) = Unit
        override suspend fun downloadArtifact(buildId: String): ByteArray = artifact
    }

    @Test
    fun successPathDownloadsArtifactAndResolvesUploader() = runTest {
        val api = ScriptedBuildApi(
            create = BuildDto("b1", "QUEUED"),
            statuses = listOf(BuildDto("b1", "RUNNING"), BuildDto("b1", "SUCCEEDED")),
            logs = listOf(BuildLogDto(0, "INFO", "compiling")),
            artifact = ByteArray(100),
        )
        val workflow = BuildWorkflow(api, registry(), delay = { })

        workflow.start("esp32:esp32:esp32s3", "project/sketch.ino", "k1")

        val state = workflow.state.value
        assertIs<BuildWorkflowState.Succeeded>(state)
        assertTrue(state.artifactSize == 100, "artifact size")
        assertTrue(state.uploadPlan.contains("Espressif"), "uploader resolved: ${state.uploadPlan}")
    }

    @Test
    fun offlineWhenApiUnreachable() = runTest {
        val api = ScriptedBuildApi(
            create = BuildDto("b1", "QUEUED"),
            statuses = emptyList(),
            logs = emptyList(),
            artifact = ByteArray(0),
            createFails = true,
        )
        val workflow = BuildWorkflow(api, registry(), delay = { })

        workflow.start("esp32:esp32:esp32s3", "project/sketch.ino", "k2")

        assertIs<BuildWorkflowState.Offline>(workflow.state.value)
    }

    @Test
    fun failedBuildCapturesDiagnostics() = runTest {
        val api = ScriptedBuildApi(
            create = BuildDto("b1", "QUEUED"),
            statuses = listOf(BuildDto("b1", "FAILED", "error: expected ';'")),
            logs = listOf(BuildLogDto(0, "ERROR", "compile failed")),
            artifact = ByteArray(0),
        )
        val workflow = BuildWorkflow(api, registry(), delay = { })

        workflow.start("arduino:avr:uno", "project/sketch.ino", "k3")

        val state = workflow.state.value
        assertIs<BuildWorkflowState.Failed>(state)
        assertTrue(state.diagnostics.any { it.contains("error:") }, state.diagnostics.toString())
    }

    @Test
    fun unoResolvesStk500Plan() = runTest {
        val api = ScriptedBuildApi(
            create = BuildDto("b2", "QUEUED"),
            statuses = listOf(BuildDto("b2", "SUCCEEDED")),
            logs = emptyList(),
            artifact = ByteArray(50),
        )
        val workflow = BuildWorkflow(api, registry(), delay = { })

        workflow.start("arduino:avr:uno", "project/sketch.ino", "k4")

        val state = workflow.state.value
        assertIs<BuildWorkflowState.Succeeded>(state)
        assertTrue(state.uploadPlan.contains("STK500"), state.uploadPlan)
    }

    @Test
    fun incrementalLogsDeduplicateAcrossPollsAndCaptureFinalLines() = runTest {
        val seenAfter = mutableListOf<Long?>()
        val api = object : BuildApi {
            private var polls = 0
            override suspend fun uploadSource(zipBytes: ByteArray) =
                SourceSnapshotDto("sources/inc.zip", zipBytes.size.toLong(), "sha")
            override suspend fun create(
                boardFqbn: String,
                sourceRef: String,
                idempotencyKey: String?,
                lockedDependencies: List<BuildLockedDependency>,
            ) = BuildDto("b-inc", "QUEUED")
            override suspend fun status(buildId: String) = when (polls++) {
                0 -> BuildDto(buildId, "RUNNING")
                else -> BuildDto(buildId, "FAILED", "linker error")
            }
            override suspend fun logs(buildId: String) = emptyList<BuildLogDto>()
            override suspend fun logsSince(buildId: String, lastEventId: Long?): List<BuildLogDto> {
                seenAfter += lastEventId
                return when (lastEventId) {
                    null -> listOf(BuildLogDto(0, "INFO", "queued"), BuildLogDto(1, "INFO", "compiling"))
                    1L -> listOf(
                        BuildLogDto(1, "INFO", "compiling"), // duplicate server replay ignored
                        BuildLogDto(2, "ERROR", "undefined reference"),
                    )
                    else -> emptyList()
                }
            }
            override suspend fun cancel(buildId: String) = Unit
            override suspend fun downloadArtifact(buildId: String) = ByteArray(0)
        }
        val workflow = BuildWorkflow(api, registry(), delay = { })
        workflow.start("esp32:esp32:esp32s3", "src/main.ino", "k5")

        val state = workflow.state.value
        assertIs<BuildWorkflowState.Failed>(state)
        assertEquals(listOf("queued", "compiling", "undefined reference", "linker error"), state.diagnostics)
        assertEquals(listOf(null, 1L, 2L), seenAfter)
    }

    @Test
    fun midBuildNetworkDropTransitionsToOffline() = runTest {
        val api = object : BuildApi {
            override suspend fun uploadSource(zipBytes: ByteArray) =
                SourceSnapshotDto("sources/drop.zip", zipBytes.size.toLong(), "sha")
            override suspend fun create(
                boardFqbn: String,
                sourceRef: String,
                idempotencyKey: String?,
                lockedDependencies: List<BuildLockedDependency>,
            ) = BuildDto("b-drop", "QUEUED")
            override suspend fun status(buildId: String): BuildDto =
                throw BuildApiUnavailableException("connection reset")
            override suspend fun logs(buildId: String) = listOf(BuildLogDto(0, "INFO", "queued"))
            override suspend fun cancel(buildId: String) = Unit
            override suspend fun downloadArtifact(buildId: String) = ByteArray(0)
        }
        val workflow = BuildWorkflow(api, registry(), delay = { })
        workflow.start("esp32:esp32:esp32s3", "src/main.ino", "k6")

        assertIs<BuildWorkflowState.Offline>(workflow.state.value)
    }

    @Test
    fun buildRequestForwardsLockedDependenciesToBuildApi() = runTest {
        val api = ScriptedBuildApi(
            create = BuildDto("b-lock", "QUEUED"),
            statuses = listOf(BuildDto("b-lock", "SUCCEEDED")),
            logs = emptyList(),
            artifact = ByteArray(16),
        )
        val lock = listOf(BuildLockedDependency("arduinojson", "7.2.0", "sha-720"))
        val workflow = BuildWorkflow(api, registry(), delay = { })

        workflow.start("esp32:esp32:esp32s3", "project/sketch.ino", "k7", lock)

        assertIs<BuildWorkflowState.Succeeded>(workflow.state.value)
        assertEquals(lock, api.lastLockedDependencies)
    }

    @Test
    fun startWithSourcesUploadsZipAndPassesReturnedSourceRef() = runTest {
        val api = ScriptedBuildApi(
            create = BuildDto("b-src", "QUEUED"),
            statuses = listOf(BuildDto("b-src", "SUCCEEDED")),
            logs = emptyList(),
            artifact = ByteArray(32),
        )
        val workflow = BuildWorkflow(api, registry(), delay = { })

        workflow.startWithSources(
            "esp32:esp32:esp32s3",
            mapOf("src/main.ino" to "void setup(){}\nvoid loop(){}\n"),
            "k-src",
        )

        assertIs<BuildWorkflowState.Succeeded>(workflow.state.value)
        assertTrue(api.uploadedZipSize > 30)
        assertEquals("sources/uploaded-1.zip", api.lastSourceRef)
    }

    @Test
    fun http401TransitionsToFailedInsteadOfOffline() = runTest {
        val api = ScriptedBuildApi(
            create = BuildDto("b-unauth", "QUEUED"),
            statuses = emptyList(),
            logs = emptyList(),
            artifact = ByteArray(0),
            createHttpError = 401,
        )
        val workflow = BuildWorkflow(api, registry(), delay = { })

        workflow.start("esp32:esp32:esp32s3", "sources/x.zip", "k-401")

        val state = workflow.state.value
        assertIs<BuildWorkflowState.Failed>(state)
        assertTrue(state.diagnostics.any { it.contains("401") })
    }
}
