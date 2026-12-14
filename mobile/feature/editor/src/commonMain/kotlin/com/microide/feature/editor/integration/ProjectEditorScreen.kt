package com.microide.feature.editor.integration

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.microide.feature.editor.api.EditorTheme
import com.microide.feature.editor.engine.EditorEngine
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
import com.microide.feature.files.ProjectFileStore

/**
 * MI-031 editor integration screen: opens a project file into the platform editor engine, binds it via
 * {@link EditorFileBinding} (save/dirty), and releases the binding on dispose (screen lifecycle). The dirty
 * marker and save result are shown so text loss is visible.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectEditorScreen(
    engine: EditorEngine,
    store: ProjectFileStore,
    path: FilePath,
    darkTheme: Boolean,
    onBack: () -> Unit,
) {
    val controller = remember { engine.createController() }
    val binding = remember { EditorFileBinding(store, controller, path) }
    var dirty by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        controller.setTheme(if (darkTheme) EditorTheme.DARK else EditorTheme.LIGHT)
        val content = (store.read(path) as? FileResult.Ok)?.value ?: ""
        binding.open(content)
        dirty = binding.hasUnsavedChanges()
    }
    DisposableEffect(controller) {
        onDispose { binding.release() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(path.name()) },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
                actions = {
                    TextButton(onClick = {
                        when (val result = binding.save()) {
                            is FileResult.Ok -> message = "Saved"
                            is FileResult.Err -> message = "Save failed: ${result.error}"
                        }
                        dirty = binding.hasUnsavedChanges()
                    }) { Text("Save") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                "${engine.displayName} · ${if (dirty) "unsaved changes" else "up to date"}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            )
            message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))
            }
            engine.Content(controller, Modifier.fillMaxSize())
        }
    }
}
