package com.microide.feature.build.workflow

import com.microide.feature.build.api.BuildApi
import com.microide.feature.build.api.BuildApiUnavailableException
import com.microide.feature.build.api.BuildDto
import com.microide.feature.build.api.BuildLogDto
import com.microide.feature.usb.upload.EspSerialUploader
import com.microide.feature.usb.upload.Stk500Uploader
import com.microide.feature.usb.upload.UploaderRegistry
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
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
    ) : BuildApi {
        private var i = 0
        override suspend fun create(boardFqbn: String, sourceRef: String, idempotencyKey: String?): BuildDto {
            if (createFails) throw BuildApiUnavailableException("no network")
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
}
