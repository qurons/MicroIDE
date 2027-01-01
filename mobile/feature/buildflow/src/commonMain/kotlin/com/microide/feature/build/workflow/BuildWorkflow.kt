package com.microide.feature.build.workflow

import com.microide.feature.build.api.BuildApi
import com.microide.feature.build.api.BuildApiHttpException
import com.microide.feature.build.api.BuildApiUnavailableException
import com.microide.feature.build.api.BuildLockedDependency
import com.microide.feature.build.api.WorkspaceZipPacker
import com.microide.feature.usb.upload.Avr109Uploader
import com.microide.feature.usb.upload.EspSerialUploader
import com.microide.feature.usb.upload.FirmwareArtifact
import com.microide.feature.usb.upload.Stk500Uploader
import com.microide.feature.usb.upload.Stk500v2Uploader
import com.microide.feature.usb.upload.UploaderRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Drives the mobile build workflow (MI-118): submit → poll status + stream logs → on success download the
 * artifact and resolve a flashing plan through the MI-123 [UploaderRegistry]. States map to the UI
 * (submitting/running/succeeded/failed/cancelled/offline).
 *
 * Depends only on the [BuildApi] port, so the HTTP transport (real backend) is swappable; the PoC uses
 * [com.microide.feature.build.api.InMemoryBuildApi]. [delay] is injectable so tests run without wall-clock time.
 */
class BuildWorkflow(
    private val api: BuildApi,
    private val registry: UploaderRegistry = UploaderRegistry(listOf(EspSerialUploader(), Stk500Uploader(), Stk500v2Uploader(), Avr109Uploader())),
    private val delay: suspend (Long) -> Unit = ::delay,
    private val pollMs: Long = 500,
    private val maxPolls: Int = 240,
) {
    private val _state = MutableStateFlow<BuildWorkflowState>(BuildWorkflowState.Idle)
    val state: StateFlow<BuildWorkflowState> = _state.asStateFlow()

    private var currentId: String? = null

    /**
     * Packs the user's real workspace source files into an immutable ZIP archive, uploads it to
     * `POST /api/v1/builds/sources`, and launches the cloud build against that exact snapshot (P0-01).
     */
    suspend fun startWithSources(
        boardFqbn: String,
        sources: Map<String, String>,
        idempotencyKey: String?,
        lockedDependencies: List<BuildLockedDependency> = emptyList(),
    ) {
        _state.value = BuildWorkflowState.Submitting
        try {
            val zipBytes = WorkspaceZipPacker.pack(sources)
            val snapshot = api.uploadSource(zipBytes)
            start(boardFqbn, snapshot.sourceRef, idempotencyKey, lockedDependencies)
        } catch (e: BuildApiHttpException) {
            _state.value = BuildWorkflowState.Failed("http-${e.statusCode}", listOf("HTTP ${e.statusCode}: ${e.message}"))
        } catch (e: BuildApiUnavailableException) {
            _state.value = BuildWorkflowState.Offline(e.message ?: "backend unreachable")
        } catch (e: IllegalArgumentException) {
            _state.value = BuildWorkflowState.Failed("invalid-source", listOf(e.message ?: "Invalid workspace sources"))
        }
    }

    suspend fun start(
        boardFqbn: String,
        sourceRef: String,
        idempotencyKey: String?,
        lockedDependencies: List<BuildLockedDependency> = emptyList(),
    ) {
        _state.value = BuildWorkflowState.Submitting
        try {
            val created = api.create(boardFqbn, sourceRef, idempotencyKey, lockedDependencies)
            currentId = created.id

            var status = created
            val logs = mutableListOf<String>()
            val seenSeq = mutableSetOf<Long>()
            var lastSeq: Long? = null
            var polls = 0

            suspend fun pullLogs(buildId: String) {
                for (entry in api.logsSince(buildId, lastSeq)) {
                    if (seenSeq.add(entry.seq)) {
                        logs += entry.message
                        if (lastSeq == null || entry.seq > lastSeq!!) {
                            lastSeq = entry.seq
                        }
                    }
                }
            }

            while (polls < maxPolls && !status.isTerminal) {
                pullLogs(status.id)
                _state.value = BuildWorkflowState.Running(status.id, logs.toList())
                delay(pollMs)
                status = api.status(status.id)
                polls++
            }
            // Pull any final log lines emitted right as the build reached a terminal state.
            pullLogs(status.id)

            when (status.status) {
                "SUCCEEDED" -> succeed(boardFqbn, status.id)
                "FAILED" -> _state.value = BuildWorkflowState.Failed(status.id, logs + listOfNotNull(status.error))
                "CANCELLED" -> _state.value = BuildWorkflowState.Cancelled(status.id)
                else -> _state.value = BuildWorkflowState.Failed(status.id, logs + "build did not finish in time")
            }
        } catch (e: BuildApiHttpException) {
            _state.value = BuildWorkflowState.Failed("http-${e.statusCode}", listOf("HTTP ${e.statusCode}: ${e.message}"))
        } catch (e: BuildApiUnavailableException) {
            _state.value = BuildWorkflowState.Offline(e.message ?: "backend unreachable")
        }
    }

    suspend fun cancel() {
        val id = currentId ?: return
        try {
            api.cancel(id)
            _state.value = BuildWorkflowState.Cancelled(id)
        } catch (e: BuildApiHttpException) {
            _state.value = BuildWorkflowState.Failed("http-${e.statusCode}", listOf("HTTP ${e.statusCode}: ${e.message}"))
        } catch (e: BuildApiUnavailableException) {
            _state.value = BuildWorkflowState.Offline(e.message ?: "backend unreachable")
        }
    }

    private suspend fun succeed(boardFqbn: String, buildId: String) {
        val artifact = FirmwareArtifact(boardFqbn, "firmware.bin", api.downloadArtifact(buildId))
        val plan = when (val resolution = registry.resolve(artifact)) {
            is UploaderRegistry.Resolution.Supported -> "Flash via ${resolution.uploader.protocol.displayName}"
            is UploaderRegistry.Resolution.UnsupportedProtocol -> "Unsupported protocol for $boardFqbn"
            is UploaderRegistry.Resolution.NoUploaderForProtocol -> "No uploader for ${resolution.protocol.displayName}"
        }
        _state.value = BuildWorkflowState.Succeeded(buildId, artifact.sizeBytes, plan, artifact)
    }
}
