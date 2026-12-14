package com.microide.feature.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * MI-022 file explorer: renders the project file tree, creates files/folders, renames/deletes, edits file
 * content, and surfaces operation errors. [store] is injected by the app shell (MI-021 persistence).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerScreen(
    store: ProjectFileStore,
    onBack: () -> Unit,
    onOpenInEditor: ((FilePath) -> Unit)? = null,
) {
    var version by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf<FilePath?>(null) }
    var content by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<Dialog?>(null) }

    val tree = remember(version) { (store.tree() as? FileResult.Ok)?.value ?: emptyList() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Files (MI-022)") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
                actions = {
                    TextButton(onClick = { dialog = Dialog.NewFile }) { Text("+File") }
                    TextButton(onClick = { dialog = Dialog.NewFolder }) { Text("+Dir") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            LazyColumn(Modifier.weight(1f)) {
                items(flatten(tree), key = { it.first.path.pathString }) { (node, depth) ->
                    Row(Modifier.fillMaxWidth().padding(start = (8 + depth * 16).dp, top = 4.dp, bottom = 4.dp)) {
                        TextButton(onClick = {
                            selected = node.path
                            content = (store.read(node.path) as? FileResult.Ok)?.value ?: ""
                        }, modifier = Modifier.weight(1f)) {
                            Text(if (node.isDirectory) "📁 ${node.name}" else "   ${node.name}")
                        }
                        if (!node.isDirectory && onOpenInEditor != null) {
                            TextButton(onClick = { onOpenInEditor(node.path) }) { Text("Edit") }
                        }
                        TextButton(onClick = { dialog = Dialog.Rename(node.path) }) { Text("Rename") }
                        TextButton(onClick = {
                            error = store.delete(node.path).toErrorOrNull()
                            version++
                        }) { Text("Delete") }
                    }
                }
            }
            selected?.let {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    minLines = 3,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 12.dp)) {
                    TextButton(onClick = {
                        error = store.write(it, content).toErrorOrNull()
                        version++
                    }) { Text("Save") }
                }
            }
        }
    }

    val dlg = dialog
    if (dlg != null) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(dlg.title()) },
            text = { OutlinedTextField(value = input, onValueChange = { input = it }, singleLine = true, label = { Text(dlg.label()) }) },
            confirmButton = {
                TextButton(onClick = {
                    val result: FileResult<*> = fileResultOf {
                        when (dlg) {
                            Dialog.NewFile -> when (val r = store.createFile(FilePath.of(input), "")) {
                                is FileResult.Err -> throw FileOperationException(r.error)
                                is FileResult.Ok -> Unit
                            }
                            Dialog.NewFolder -> when (val r = store.mkdir(FilePath.of(input))) {
                                is FileResult.Err -> throw FileOperationException(r.error)
                                is FileResult.Ok -> Unit
                            }
                            is Dialog.Rename -> when (val r = store.rename(dlg.path, input.substringAfterLast('/'))) {
                                is FileResult.Err -> throw FileOperationException(r.error)
                                is FileResult.Ok -> Unit
                            }
                        }
                    }
                    error = result.toErrorOrNull()
                    version++
                    dialog = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )
    }
}

private sealed interface Dialog {
    data object NewFile : Dialog
    data object NewFolder : Dialog
    data class Rename(val path: FilePath) : Dialog
}

private fun Dialog.title() = when (this) {
    Dialog.NewFile -> "New file"
    Dialog.NewFolder -> "New folder"
    is Dialog.Rename -> "Rename ${path.name()}"
}

private fun Dialog.label() = when (this) {
    is Dialog.Rename -> "new name"
    else -> "path (e.g. src/main.ino)"
}

private fun FileResult<*>.toErrorOrNull(): String? =
    (this as? FileResult.Err)?.error?.let { "Operation failed: $it" }

/** Depth-first flatten of the tree into (node, indentDepth) pairs for a single lazy list. */
private fun flatten(nodes: List<FileNode>, depth: Int = 0): List<Pair<FileNode, Int>> =
    nodes.flatMap { listOf(it to depth) + if (it.isDirectory) flatten(it.children, depth + 1) else emptyList() }
