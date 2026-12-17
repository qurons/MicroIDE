package com.microide.feature.build.workflow

import com.microide.feature.build.api.BuildLockedDependency
import kotlinx.coroutines.flow.StateFlow

/** What to build: the board and its menu options (FlashSize, PSRAM, …). */
data class BuildRequest(
    val boardFqbn: String,
    val boardOptions: Map<String, String> = emptyMap(),
    val lockedDependencies: List<BuildLockedDependency> = emptyList(),
)

/**
 * Common contract of the cloud [BuildWorkflow] and the on-device
 * [com.microide.feature.build.local.LocalBuildOrchestrator], so [com.microide.feature.build.ui.BuildScreen]
 * renders either one through the same [BuildWorkflowState] machine.
 */
interface BuildEngine {
    val state: StateFlow<BuildWorkflowState>

    /** True for the on-device compiler (no network needed). */
    val isOffline: Boolean

    suspend fun build(request: BuildRequest)
    suspend fun cancel()
}
