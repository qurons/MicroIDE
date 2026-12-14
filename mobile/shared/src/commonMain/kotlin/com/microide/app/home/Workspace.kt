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
        WorkspaceFeature("projects", "Projects", "Create, open and manage local sketches", "EPIC 02", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("editor", "Code Editor", "C/C++ and Arduino syntax highlighting", "EPIC 03", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("files", "File Explorer", "Atomic workspace files and folders", "EPIC 02", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("build", "Cloud Build", "Isolated compilation and diagnostics", "EPIC 06", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("devices", "USB Devices", "Detect Arduino and ESP32 over OTG", "EPIC 07", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("serial", "Serial Monitor", "Live RX/TX console, baud and HEX", "EPIC 07", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("upload", "Firmware Flash", "USB bootloader upload pipeline", "EPIC 07", FeatureStatus.PLANNED),
        WorkspaceFeature("boards", "Board Manager", "Boards, packages and flash options", "EPIC 04", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("libraries", "Libraries", "Search, install and lock dependencies", "EPIC 08", FeatureStatus.IN_DEVELOPMENT),
        WorkspaceFeature("account", "Account & Security", "Hardware-backed Keystore cloud session", "EPIC 10", FeatureStatus.IN_DEVELOPMENT),
    )

    fun byStatus(status: FeatureStatus): List<WorkspaceFeature> = features.filter { it.status == status }
}
