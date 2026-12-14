package com.microide.feature.build.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.microide.feature.build.api.BuildLockedDependency
import com.microide.feature.build.workflow.BuildWorkflow
import com.microide.feature.build.workflow.BuildWorkflowState
import kotlinx.coroutines.launch

/**
 * MI-118 build screen: pick a board, start/cancel a cloud build, and show live status + logs, then the result
 * (artifact size + the upload plan resolved from the MI-123 uploader registry). [workflow] is injected by the
 * app shell from the AppGraph (MI-012 DI).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildScreen(
    workflow: BuildWorkflow,
    onBack: () -> Unit,
    lockedDependencies: List<BuildLockedDependency> = emptyList(),
) {
    val scope = rememberCoroutineScope()
    val state by workflow.state.collectAsState()
    var board by remember { mutableStateOf(BOARDS.first()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Build (MI-118)") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BOARDS.forEach { b ->
                    FilterChip(selected = b == board, onClick = { board = b }, label = { Text(b.substringAfterLast(':')) })
                }
            }
            if (lockedDependencies.isNotEmpty()) {
                Text(
                    "Locked dependencies (${lockedDependencies.size}): " +
                        lockedDependencies.joinToString { "${it.libraryId}@${it.version}" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val busy = state is BuildWorkflowState.Submitting || state is BuildWorkflowState.Running
                Button(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            workflow.start(board, "project/sketch.ino", "mobile-$board", lockedDependencies)
                        }
                    },
                ) { Text(if (busy) "Building…" else "Build") }
                TextButton(enabled = busy, onClick = { scope.launch { workflow.cancel() } }) { Text("Cancel") }
            }
            ResultView(state)
        }
    }
}

@Composable
private fun ResultView(state: BuildWorkflowState) {
    when (state) {
        BuildWorkflowState.Idle -> Text("Ready. Choose a board and start a cloud build.", style = MaterialTheme.typography.bodyMedium)
        BuildWorkflowState.Submitting -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Submitting build…", style = MaterialTheme.typography.bodyMedium)
        }
        is BuildWorkflowState.Running -> {
            Text("Build ${state.buildId} — running", style = MaterialTheme.typography.titleSmall)
            LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(state.logs) { line -> Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
            }
        }
        is BuildWorkflowState.Succeeded -> {
            Text("Succeeded", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text("Artifact: ${state.artifactSize} bytes", style = MaterialTheme.typography.bodyMedium)
            Text(state.uploadPlan, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        is BuildWorkflowState.Failed -> {
            Text("Failed", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
            state.diagnostics.forEach { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
        }
        is BuildWorkflowState.Cancelled -> Text("Build ${state.buildId} cancelled", style = MaterialTheme.typography.bodyMedium)
        is BuildWorkflowState.Offline -> Text("Offline: ${state.message}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
}

private val BOARDS = listOf("esp32:esp32:esp32s3", "arduino:avr:uno")
