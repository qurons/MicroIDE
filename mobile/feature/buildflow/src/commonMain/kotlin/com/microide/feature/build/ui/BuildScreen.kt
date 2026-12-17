package com.microide.feature.build.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.AppStrings
import com.microide.core.common.i18n.Strings
import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.time.EpochClock
import com.microide.feature.build.api.BuildLockedDependency
import com.microide.feature.build.offline.OfflineBuildOrchestrator
import com.microide.feature.build.offline.OfflineBuildResult
import com.microide.feature.build.workflow.BuildWorkflow
import com.microide.feature.build.workflow.BuildWorkflowState
import com.microide.feature.catalog.BoardDefinitions
import com.microide.feature.catalog.BoardSpec
import com.microide.feature.files.FileNode
import com.microide.feature.files.FileResult
import com.microide.feature.files.ProjectFileStore
import com.microide.feature.usb.model.UsbDeviceDescriptor
import com.microide.feature.usb.upload.FirmwareArtifact
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Obsidian Studio Dual-Mode Build & Flash Pipeline screen (MI-118 / Tasks 1, 2 & 4):
 * - 18-board grouped selector (13 Arduino AVR + 3 ESP32 + 2 ESP8266)
 * - Cloud Build (live arduino-cli) + Offline Local Build orchestrator toggle
 * - Live USB device awareness + multi-chipset flash + ESP32-S3 Native USB guidance
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildScreen(
    workflow: BuildWorkflow,
    onBack: () -> Unit,
    lockedDependencies: List<BuildLockedDependency> = emptyList(),
    selectedBoardId: String = "esp32:esp32:esp32s3",
    onSelectBoardId: (String) -> Unit = {},
    selectedDeviceLabel: String? = null,
    connectedUsbDevice: UsbDeviceDescriptor? = null,
    offlineOrchestrator: OfflineBuildOrchestrator? = null,
    fileStore: ProjectFileStore? = null,
    unsavedSources: Map<String, String> = emptyMap(),
    session: BuildSessionState = remember { BuildSessionState() },
    actionScope: CoroutineScope = rememberCoroutineScope(),
    workflowProvider: () -> BuildWorkflow = { workflow },
    isCloudSignedIn: Boolean = true,
    onOpenProfile: (() -> Unit)? = null,
    onRefreshAuth: (suspend () -> Boolean)? = null,
    strings: AppStrings = Strings.of(AppLanguage.UZ),
    onFlashFirmware: (suspend (FirmwareArtifact, (String) -> Unit) -> AppResult<String>)? = null,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
) {
    val cloudState by workflow.state.collectAsState()
    val sessionState by session.state.collectAsState()
    var boardSpec by remember(selectedBoardId) {
        mutableStateOf(BoardDefinitions.findById(selectedBoardId) ?: BoardDefinitions.boards.first { it.id == "esp32:esp32:esp32s3" })
    }
    var boardMenuExpanded by remember { mutableStateOf(false) }

    val useOfflineMode = sessionState.useOfflineMode
    val offlineRunning = sessionState.offlineRunning
    val offlineLogs = sessionState.offlineLogs
    val offlineResult = sessionState.offlineResult
    val flashing = sessionState.flashing
    val flashStatus = sessionState.flashStatus
    val flashErrorCode = sessionState.flashErrorCode

    val effectiveState: BuildWorkflowState = if (!useOfflineMode) {
        cloudState
    } else {
        when {
            offlineRunning -> BuildWorkflowState.Running("offline-${boardSpec.boardId}", offlineLogs)
            offlineResult is OfflineBuildResult.Success -> {
                val ok = offlineResult as OfflineBuildResult.Success
                BuildWorkflowState.Succeeded(
                    buildId = "offline-${boardSpec.boardId}",
                    artifactSize = ok.artifact.sizeBytes,
                    uploadPlan = "Offline ${ok.format.name} · Flash ${ok.memoryUsage.flashPercent}% · RAM ${ok.memoryUsage.ramPercent}%",
                    artifact = ok.artifact,
                )
            }
            offlineResult is OfflineBuildResult.Error -> {
                val err = offlineResult as OfflineBuildResult.Error
                BuildWorkflowState.Failed("offline-${boardSpec.boardId}", err.logs)
            }
            else -> BuildWorkflowState.Idle
        }
    }

    val busy = effectiveState is BuildWorkflowState.Submitting || effectiveState is BuildWorkflowState.Running

    val (badgeText, badgeBg, badgeFg) = when (effectiveState) {
        BuildWorkflowState.Idle -> Triple("READY", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
        BuildWorkflowState.Submitting, is BuildWorkflowState.Running -> Triple("BUILDING", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
        is BuildWorkflowState.Succeeded -> Triple("SUCCEEDED", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.secondary)
        is BuildWorkflowState.Failed, is BuildWorkflowState.Offline -> Triple("FAILED", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error)
        is BuildWorkflowState.Cancelled -> Triple("CANCELLED", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.tertiary)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(
                            if (useOfflineMode) "Offline Build" else strings.cloudBuildTitle,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            if (useOfflineMode) {
                                "Offline Local · ${BoardDefinitions.boards.size} boards"
                            } else {
                                "arduino-cli · ${BoardDefinitions.boards.size} boards"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    Surface(
                        color = badgeBg,
                        shape = CircleShape,
                        modifier = Modifier.padding(end = 14.dp),
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .padding(bottom = bottomPadding.calculateBottomPadding() + 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 1. Build Engine Mode Switcher (Cloud vs Offline Local)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(false to "Cloud Build", true to "Offline Local").forEach { (offline, label) ->
                        val active = useOfflineMode == offline
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable(enabled = !busy) { session.setOfflineMode(offline) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 1b. Clear notice when not signed in to MicroIDE Cloud (so user knows 2048B demo build is not real firmware)
            if (!useOfflineMode && !isCloudSignedIn) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Demo mode (2 KB stub). Sign in on Profile for real cloud firmware.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        if (onOpenProfile != null) {
                            Surface(
                                onClick = onOpenProfile,
                                color = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = strings.dockHub,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Grouped 18-Board Selector (Arduino AVR 13 + ESP32 3 + ESP8266 2)
            ExposedDropdownMenuBox(
                expanded = boardMenuExpanded,
                onExpandedChange = { if (!busy) boardMenuExpanded = it },
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = "${boardSpec.name} · ${boardSpec.flashDisplay}",
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text("Target Board (${BoardDefinitions.boards.size} supported)") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = boardMenuExpanded) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = boardMenuExpanded,
                    onDismissRequest = { boardMenuExpanded = false },
                ) {
                    BoardDefinitions.groupedByPlatform().forEach { (platform, platformBoards) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${platform.displayName.uppercase()} (${platformBoards.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            },
                            enabled = false,
                            onClick = {},
                        )
                        platformBoards.forEach { candidate ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                candidate.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (candidate.id == boardSpec.id) FontWeight.Bold else FontWeight.Normal,
                                            )
                                            Text(
                                                "${candidate.build.mcu} · ${candidate.upload.protocol} · ${candidate.upload.speed}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            candidate.flashDisplay,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = if (candidate.id == boardSpec.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                onClick = {
                                    boardSpec = candidate
                                    onSelectBoardId(candidate.id)
                                    boardMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            if (lockedDependencies.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "${strings.lockedLibsPrefix} (${lockedDependencies.size}): " +
                            lockedDependencies.joinToString { "${it.libraryId}@${it.version}" },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            // 3. 4-Step Pipeline Stepper Card + Flash Trigger
            PipelineStepperCard(
                state = effectiveState,
                strings = strings,
                selectedDeviceLabel = selectedDeviceLabel ?: connectedUsbDevice?.displayLabel(),
                flashing = flashing,
                flashStatus = flashStatus,
                onFlash = if (onFlashFirmware != null) {
                    { artifact ->
                        if (!flashing) {
                            session.startFlash("Connecting USB…")
                            actionScope.launch {
                                val res = onFlashFirmware(artifact) { stage -> session.updateFlashStatus(stage) }
                                when (res) {
                                    is AppResult.Success -> {
                                        session.finishFlashSuccess("✓ ${res.value}")
                                    }
                                    is AppResult.Failure -> {
                                        val detail = (res.error as? AppError.Device)?.detail
                                        val msg = if (!detail.isNullOrBlank()) {
                                            "Flash failed: $detail"
                                        } else {
                                            "Flash failed: ${res.error.code}"
                                        }
                                        session.finishFlashFailure(res.error.code, msg)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    null
                },
            )

            // 4. Actionable ESP32-S3 Native USB Guidance Card (Task 4)
            if (flashErrorCode != null && connectedUsbDevice?.id?.vendorId == 0x303A && connectedUsbDevice.id.productId == 0x1001) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "ESP32-S3 Native USB (303A:1001) detected",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            "1. Switch cable to the COM port (CP2102/CH340 UART bridge), OR\n" +
                                "2. Hold BOOT → press RST → release BOOT to enter Download Mode, then tap Flash again.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            // 5. Dark Terminal Log Console Well
            Surface(
                color = Color(0xFF090C11),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                ConsoleContent(state = effectiveState, strings = strings)
            }

            // 6. Primary Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    onClick = {
                        if (useOfflineMode) {
                            actionScope.launch {
                                session.startOfflineRun("[offline] Starting local build for ${boardSpec.name}…")
                                val orch = offlineOrchestrator
                                if (orch == null) {
                                    session.finishOfflineRun(
                                        OfflineBuildResult.Error(
                                            stage = "toolchain",
                                            message = "Offline toolchain runner unavailable on this platform.",
                                            logs = listOf("[offline] Toolchain runner not configured on this platform. Use Cloud Build."),
                                            missingToolchain = true,
                                        ),
                                    )
                                } else {
                                    val files = readWorkspaceSources(fileStore, unsavedSources)
                                    val result = withContext(Dispatchers.Default) {
                                        orch.build(boardSpec.id, files) { progress ->
                                            session.appendOfflineLog("[${progress.stage.label}] ${progress.percent}% — ${progress.message}")
                                        }
                                    }
                                    session.finishOfflineRun(result)
                                }
                            }
                        } else {
                            actionScope.launch {
                                onRefreshAuth?.invoke()
                                val key = "mobile-${boardSpec.id}-${EpochClock.System.nowMillis()}"
                                workflowProvider().start(boardSpec.compileFqbn, "project/sketch.ino", key, lockedDependencies)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text(
                        when {
                            busy -> strings.compilingFirmware
                            useOfflineMode -> "Build Offline (${boardSpec.platform.outputFormat.uppercase()})"
                            else -> strings.startCloudBuild
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (busy && !useOfflineMode) {
                    OutlinedButton(
                        onClick = { actionScope.launch { workflowProvider().cancel() } },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text(strings.cancel)
                    }
                }
            }
        }
    }
}

private fun readWorkspaceSources(
    store: ProjectFileStore?,
    unsavedSources: Map<String, String> = emptyMap(),
): Map<String, String> {
    if (store == null) {
        return mapOf(
            "src/main.ino" to "void setup() { pinMode(13, OUTPUT); }\nvoid loop() { digitalWrite(13, HIGH); delay(500); }\n",
        ) + unsavedSources
    }
    val out = linkedMapOf<String, String>()
    fun walk(nodes: List<FileNode>) {
        nodes.forEach { node ->
            if (node.isDirectory) {
                walk(node.children)
            } else {
                val path = node.path.pathString
                if (path.endsWith(".ino") || path.endsWith(".h") || path.endsWith(".hpp") || path.endsWith(".cpp") || path.endsWith(".c")) {
                    (store.read(node.path) as? FileResult.Ok)?.let { out[path] = it.value }
                }
            }
        }
    }
    (store.tree() as? FileResult.Ok)?.let { walk(it.value) }
    unsavedSources.forEach { (path, content) ->
        if (path.endsWith(".ino") || path.endsWith(".h") || path.endsWith(".hpp") || path.endsWith(".cpp") || path.endsWith(".c")) {
            out[path] = content
        }
    }
    return out
}

@Composable
private fun PipelineStepperCard(
    state: BuildWorkflowState,
    strings: AppStrings,
    selectedDeviceLabel: String? = null,
    flashing: Boolean = false,
    flashStatus: String? = null,
    onFlash: ((FirmwareArtifact) -> Unit)? = null,
) {
    val activeStep = when (state) {
        BuildWorkflowState.Idle -> 0
        BuildWorkflowState.Submitting -> 1
        is BuildWorkflowState.Running -> 3
        is BuildWorkflowState.Succeeded -> 4
        is BuildWorkflowState.Failed, is BuildWorkflowState.Cancelled, is BuildWorkflowState.Offline -> 2
    }
    val steps = listOf(strings.stepQueue, strings.stepPrep, strings.stepCompile, strings.stepPack)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                steps.forEachIndexed { idx, label ->
                    val done = activeStep > idx
                    val active = activeStep == idx + 1 && (state is BuildWorkflowState.Submitting || state is BuildWorkflowState.Running)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        done -> MaterialTheme.colorScheme.secondaryContainer
                                        active -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (done) "✓" else "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    done -> MaterialTheme.colorScheme.secondary
                                    active -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (done || active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (state is BuildWorkflowState.Submitting || state is BuildWorkflowState.Running) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape))
            }
            if (state is BuildWorkflowState.Succeeded) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "${strings.artifactReadyPrefix} (${state.artifactSize} B)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            state.uploadPlan,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        if (state.artifact != null && onFlash != null) {
                            Button(
                                enabled = !flashing,
                                onClick = { onFlash(state.artifact) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary,
                                ),
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            ) {
                                val target = selectedDeviceLabel ?: "USB"
                                Text(
                                    if (flashing) "${strings.flashingPrefix} $target…" else "${strings.flashToPrefix} $target",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        flashStatus?.let { msg ->
                            Text(
                                msg,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleContent(state: BuildWorkflowState, strings: AppStrings) {
    when (state) {
        BuildWorkflowState.Idle -> Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "[ready] Worker policy: --network=none --read-only --cap-drop=ALL",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF64748B),
            )
            Text(
                strings.buildReadyHint,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF94A3B8),
            )
        }
        BuildWorkflowState.Submitting -> Column(Modifier.padding(14.dp)) {
            Text(
                "[queue] Submitting snapshot with idempotency key…",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF38BDF8),
            )
        }
        is BuildWorkflowState.Running -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text(
                    "[build:${state.buildId}] streaming logs…",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF38BDF8),
                )
            }
            items(state.logs) { line ->
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFE2E8F0),
                )
            }
        }
        is BuildWorkflowState.Succeeded -> Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "[done] ✓ Compilation succeeded (${state.artifactSize} bytes)",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF4ADE80),
            )
            Text(
                "[flash] ${state.uploadPlan}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFFCBD5E1),
            )
        }
        is BuildWorkflowState.Failed -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text(
                    "[error] Build failed",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFFB7185),
                )
            }
            items(state.diagnostics) { line ->
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFFDA4AF),
                )
            }
        }
        is BuildWorkflowState.Cancelled -> Column(Modifier.padding(14.dp)) {
            Text(
                "[cancelled] Build ${state.buildId} cancelled by user.",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFFFBBF24),
            )
        }
        is BuildWorkflowState.Offline -> Column(Modifier.padding(14.dp)) {
            Text(
                "[offline] ${state.message}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFFFB7185),
            )
        }
    }
}
