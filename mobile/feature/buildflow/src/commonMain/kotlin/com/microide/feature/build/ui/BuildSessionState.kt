package com.microide.feature.build.ui

import com.microide.feature.build.offline.OfflineBuildResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class BuildSessionSnapshot(
    val useOfflineMode: Boolean = false,
    val offlineRunning: Boolean = false,
    val offlineLogs: List<String> = emptyList(),
    val offlineResult: OfflineBuildResult? = null,
    val flashing: Boolean = false,
    val flashStatus: String? = null,
    val flashErrorCode: String? = null,
)

/**
 * Workspace-scoped Build & Flash UI state that survives switching bottom-bar tabs (Code ↔ Build ↔ Serial).
 */
class BuildSessionState {
    private val _state = MutableStateFlow(BuildSessionSnapshot())
    val state: StateFlow<BuildSessionSnapshot> = _state.asStateFlow()

    fun setOfflineMode(offline: Boolean) {
        _state.update { it.copy(useOfflineMode = offline) }
    }

    fun startOfflineRun(initialLog: String) {
        _state.update {
            it.copy(
                offlineRunning = true,
                offlineResult = null,
                offlineLogs = listOf(initialLog),
            )
        }
    }

    fun appendOfflineLog(line: String) {
        _state.update { it.copy(offlineLogs = it.offlineLogs + line) }
    }

    fun finishOfflineRun(result: OfflineBuildResult) {
        _state.update {
            it.copy(
                offlineRunning = false,
                offlineResult = result,
            )
        }
    }

    fun startFlash(initialStatus: String) {
        _state.update {
            it.copy(
                flashing = true,
                flashErrorCode = null,
                flashStatus = initialStatus,
            )
        }
    }

    fun updateFlashStatus(status: String) {
        _state.update { it.copy(flashStatus = status) }
    }

    fun finishFlashSuccess(message: String) {
        _state.update {
            it.copy(
                flashing = false,
                flashStatus = message,
                flashErrorCode = null,
            )
        }
    }

    fun finishFlashFailure(errorCode: String, message: String) {
        _state.update {
            it.copy(
                flashing = false,
                flashStatus = message,
                flashErrorCode = errorCode,
            )
        }
    }
}
