package com.microide.feature.build.workflow

/**
 * UI states for the mobile build workflow (MI-118). Covers the acceptance states: submitting/running (loading),
 * succeeded (result), failed (diagnostics), cancelled, and offline.
 */
sealed interface BuildWorkflowState {
    data object Idle : BuildWorkflowState
    data object Submitting : BuildWorkflowState
    data class Running(val buildId: String, val logs: List<String>) : BuildWorkflowState
    data class Succeeded(val buildId: String, val artifactSize: Int, val uploadPlan: String) : BuildWorkflowState
    data class Failed(val buildId: String, val diagnostics: List<String>) : BuildWorkflowState
    data class Cancelled(val buildId: String) : BuildWorkflowState
    data class Offline(val message: String) : BuildWorkflowState
}
