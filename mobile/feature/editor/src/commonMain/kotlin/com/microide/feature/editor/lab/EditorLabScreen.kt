package com.microide.feature.editor.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.microide.feature.editor.api.EditorDocument
import com.microide.feature.editor.api.EditorTheme
import com.microide.feature.editor.engine.EditorEngine
import com.microide.feature.editor.engine.platformEditorEngines
import kotlin.time.TimeSource

/**
 * MI-030 "Editor Lab": interactive side-by-side of the editor candidates on generated sources.
 * This is a PoC screen, not the production editor (MI-031).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorLabScreen(
    onBack: () -> Unit,
    darkTheme: Boolean,
    engines: List<EditorEngine> = remember { platformEditorEngines() },
) {
    var engine by remember { mutableStateOf(engines.first()) }
    var lines by remember { mutableStateOf(SampleSources.benchmarkLineCounts.first()) }
    var loadMillis by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Editor Lab (MI-030)") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ChipRow {
                engines.forEach { e ->
                    FilterChip(selected = e == engine, onClick = { engine = e }, label = { Text(e.displayName) })
                }
            }
            ChipRow {
                SampleSources.benchmarkLineCounts.forEach { n ->
                    FilterChip(selected = n == lines, onClick = { lines = n }, label = { Text("${n / 1000}k lines") })
                }
            }
            key(engine, lines) {
                val controller = remember { engine.createController() }
                LaunchedEffect(Unit) {
                    controller.setTheme(if (darkTheme) EditorTheme.DARK else EditorTheme.LIGHT)
                    val text = SampleSources.generate(lines)
                    val mark = TimeSource.Monotonic.markNow()
                    controller.setDocument(EditorDocument("bench.ino", text))
                    withFrameNanos { }
                    withFrameNanos { }
                    loadMillis = mark.elapsedNow().inWholeMilliseconds
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "${engine.license} · load ${loadMillis?.let { "$it ms" } ?: "…"}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                    )
                    TextButton(onClick = { controller.undo() }) { Text("Undo") }
                    TextButton(onClick = { controller.redo() }) { Text("Redo") }
                }
                engine.Content(controller, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}
