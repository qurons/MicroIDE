package com.microide.feature.build.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.AppStrings
import com.microide.core.common.i18n.Strings
import com.microide.core.common.result.AppResult
import com.microide.feature.build.api.BuildLockedDependency
import com.microide.feature.build.workflow.BuildEngine
import com.microide.feature.build.workflow.BuildRequest
import com.microide.feature.build.workflow.BuildWorkflowState
import com.microide.feature.usb.upload.FirmwareArtifact
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Obsidian Studio Build & Flash Pipeline screen (MI-118 + offline build spec):
 * Offline/Cloud mode switch, board selector, 4-step visual build pipeline, dark log console well,
 * artifact metadata, memory usage & upload plan card. Renders any [BuildEngine] — the cloud
 * [com.microide.feature.build.workflow.BuildWorkflow] or the on-device
 * [com.microide.feature.build.local.LocalBuildOrchestrator].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildScreen(
    workflow: BuildEngine,
    onBack: () -> Unit,
    lockedDependencies: List<BuildLockedDependency> = emptyList(),
    selectedDeviceLabel: String? = null,
    strings: AppStrings = Strings.of(AppLanguage.UZ),
    onFlashFirmware: (suspend (FirmwareArtifact, (String) -> Unit) -> AppResult<String>)? = null,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    /** Board chosen in [boardSelector]; when null the legacy two-board pills are shown. */
    selectedBoardFqbn: String? = null,
    boardOptions: Map<String, String> = emptyMap(),
    boardSelector: (@Composable () -> Unit)? = null,
    /** Shows the Offline / Cloud switch when non-null. */
    onOfflineModeChange: ((Boolean) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val state by workflow.state.collectAsState()
    var board by remember { mutableStateOf(BOARDS.first()) }
    var buildJob by remember { mutableStateOf<Job?>(null) }
    var flashing by remember { mutableStateOf(false) }
    var flashStatus by remember { mutableStateOf<String?>(null) }
    val busy = state is BuildWorkflowState.Submitting || state is BuildWorkflowState.Running

    val (badgeText, badgeBg, badgeFg) = when (state) {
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
                            if (workflow.isOffline) strings.offlineBuildTitle else strings.cloudBuildTitle,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            if (workflow.isOffline) strings.offlineBuildSubtitle else strings.cloudBuildSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onOfflineModeChange != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(true to strings.buildModeOffline, false to strings.buildModeCloud).forEach { (offline, label) ->
                        val selected = workflow.isOffline == offline
                        Surface(
                            onClick = { if (!busy && !selected) onOfflineModeChange(offline) },
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            shape = CircleShape,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            if (boardSelector != null) {
                boardSelector()
            } else {
            // Board Target Pills (legacy, when no selector is supplied)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BOARDS.forEach { b ->
                    val selected = b == board
                    val label = if (b.contains("esp32s3")) "ESP32-S3" else "Arduino Uno R3"
                    Surface(
                        onClick = { board = b },
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                        shape = CircleShape,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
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

            // 4-Step Pipeline Stepper Card
            PipelineStepperCard(
                state = state,
                strings = strings,
                selectedDeviceLabel = selectedDeviceLabel,
                flashing = flashing,
                flashStatus = flashStatus,
                onFlash = if (onFlashFirmware != null) {
                    { artifact ->
                        if (!flashing) {
                            flashing = true
                            flashStatus = "Connecting USB…"
                            scope.launch {
                                val res = onFlashFirmware(artifact) { stage -> flashStatus = stage }
                                flashStatus = when (res) {
                                    is AppResult.Success -> "✓ ${res.value}"
                                    is AppResult.Failure -> "Flash failed: ${res.error.code}"
                                }
                                flashing = false
                            }
                        }
                    }
                } else {
                    null
                },
            )

            // Dark Terminal Log Console Well (always dark for high-contrast compiler logs)
            Surface(
                color = Color(0xFF090C11),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                ConsoleContent(state = state, strings = strings)
            }

            // Primary Action Row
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
                        flashStatus = null
                        buildJob = scope.launch {
                            workflow.build(
                                BuildRequest(
                                    boardFqbn = selectedBoardFqbn ?: board,
                                    boardOptions = boardOptions,
                                    lockedDependencies = lockedDependencies,
                                ),
                            )
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text(
                        when {
                            busy -> strings.compilingFirmware
                            workflow.isOffline -> strings.startOfflineBuild
                            else -> strings.startCloudBuild
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (busy) {
                    OutlinedButton(
                        onClick = {
                            if (workflow.isOffline) buildJob?.cancel() else scope.launch { workflow.cancel() }
                        },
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
            val running = state as? BuildWorkflowState.Running
            if (running?.percent != null) {
                Text(
                    "${running.stage ?: ""} · ${running.percent}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearProgressIndicator(
                    progress = { running.percent / 100f },
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                )
            } else if (state is BuildWorkflowState.Submitting || state is BuildWorkflowState.Running) {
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
                        state.memorySummary?.let { summary ->
                            Text(
                                summary,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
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
                    if (state.stage != null) "[build:${state.buildId}] ${state.stage}…" else "[build:${state.buildId}] streaming SSE logs…",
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
        is BuildWorkflowState.Succeeded -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(state.logs) { line ->
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF94A3B8),
                )
            }
            item {
                Text(
                    "[done] ✓ Compilation succeeded (${state.artifactSize} bytes)",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF4ADE80),
                )
            }
            item {
                Text(
                    "[flash] ${state.uploadPlan}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFCBD5E1),
                )
            }
        }
        is BuildWorkflowState.Failed -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text(
                    "[error] Compilation failed",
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

private val BOARDS = listOf("esp32:esp32:esp32s3", "arduino:avr:uno")
