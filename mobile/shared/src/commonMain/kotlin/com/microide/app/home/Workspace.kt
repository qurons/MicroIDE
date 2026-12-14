package com.microide.app.home

/**
 * App-shell feature catalog. Each entry maps to a backlog epic; [status] reflects what is actually
 * implemented so the UI never advertises an untested capability (MI-155 / release gate rule).
 */
enum class FeatureStatus { AVAILABLE, IN_DEVELOPMENT, PLANNED }

data class WorkspaceFeature(
    val id: String,
    val title: String,
    val description: String,
    val epic: String,
    val status: FeatureStatus,
)

object Workspace {
    val features: List<WorkspaceFeature> = listOf(
        WorkspaceFeature("projects", "Projects", "Create, open and manage sketches (MI-020/024)", "EPIC 02", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("editor", "Code Editor", "C/C++ and Arduino editing (Editor Lab PoC)", "EPIC 03", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("files", "File Explorer", "Project files and folders (Explorer PoC)", "EPIC 02", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("build", "Build", "Cloud compilation and diagnostics (Build workflow PoC)", "EPIC 06", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("devices", "Devices", "Detect Arduino / ESP32 over USB (Discovery Lab PoC)", "EPIC 07", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("serial", "Serial Monitor", "RX/TX, baud rate, ASCII/HEX (Monitor Lab PoC)", "EPIC 07", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("upload", "Firmware Upload", "Flash firmware to the board", "EPIC 07", FeatureStatus.PLANNED),
        WorkspaceFeature("boards", "Board Manager", "Boards, platforms and versions (Browser PoC)", "EPIC 04", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("libraries", "Libraries", "Search, install and lock dependencies (MI-132)", "EPIC 08", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("account", "Account & Security", "Keystore/Keychain cloud session (MI-103/150)", "EPIC 10", FeatureStatus.IN_DEVELOPMENT),
    )

    fun byStatus(status: FeatureStatus): List<WorkspaceFeature> = features.filter { it.status == status }
}
