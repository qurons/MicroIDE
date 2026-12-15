package com.microide.feature.files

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.AppStrings
import com.microide.core.common.i18n.Strings

/**
 * Obsidian Studio Project File Explorer (MI-022):
 * Clean bordered file tree, search filter, extension tags, direct tap-to-open in Sora Editor,
 * +File/+Folder/Rename/Delete actions, and atomic storage integrity banner.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerScreen(
    store: ProjectFileStore,
    onBack: () -> Unit,
    strings: AppStrings = Strings.of(AppLanguage.UZ),
    onOpenInEditor: ((FilePath) -> Unit)? = null,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
) {
    var version by remember { mutableStateOf(0) }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<FilePath?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<Dialog?>(null) }

    val tree = remember(version) { (store.tree() as? FileResult.Ok)?.value ?: emptyList() }
    val flat = remember(tree, search) {
        val all = flatten(tree)
        if (search.isBlank()) all else all.filter { (node, _) -> node.path.pathString.contains(search.trim(), ignoreCase = true) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(strings.projectFilesTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            strings.atomicStoreSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(FileActionIcons.Back, contentDescription = strings.back)
                    }
                },
                actions = {
                    FileIconAction(
                        icon = FileActionIcons.FilePlus,
                        contentDescription = strings.addFile,
                        onClick = { dialog = Dialog.NewFile },
                        tint = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        size = 36.dp,
                        iconSize = 18.dp,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    FileIconAction(
                        icon = FileActionIcons.FolderPlus,
                        contentDescription = strings.addDir,
                        onClick = { dialog = Dialog.NewFolder },
                        tint = MaterialTheme.colorScheme.onSurface,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        size = 36.dp,
                        iconSize = 18.dp,
                        modifier = Modifier.padding(end = 10.dp),
                    )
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
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                placeholder = { Text(strings.filterFilesHint) },
                modifier = Modifier.fillMaxWidth(),
            )

            error?.let {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            // Tree Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                if (flat.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            strings.noMatchingFiles,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(flat, key = { it.first.path.pathString }) { (node, depth) ->
                            val isSelected = selected?.pathString == node.path.pathString
                            val ext = if (node.isDirectory) "DIR" else node.name.substringAfterLast('.', "TXT").uppercase()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        selected = node.path
                                        if (!node.isDirectory && onOpenInEditor != null) {
                                            onOpenInEditor(node.path)
                                        }
                                    }
                                    .padding(start = (10 + depth * 18).dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    color = if (node.isDirectory) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = ext.take(4),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = if (node.isDirectory) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Text(
                                    text = if (node.isDirectory) "${node.name}/" else node.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = if (node.isDirectory || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (!node.isDirectory && onOpenInEditor != null) {
                                    FileIconAction(
                                        icon = FileActionIcons.Edit,
                                        contentDescription = strings.edit,
                                        tint = MaterialTheme.colorScheme.primary,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                        onClick = { onOpenInEditor(node.path) },
                                    )
                                }
                                FileIconAction(
                                    icon = FileActionIcons.Rename,
                                    contentDescription = strings.rename,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                                    onClick = { dialog = Dialog.Rename(node.path) },
                                )
                                FileIconAction(
                                    icon = FileActionIcons.Delete,
                                    contentDescription = strings.delete,
                                    tint = MaterialTheme.colorScheme.error,
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                                    onClick = {
                                        error = store.delete(node.path).toErrorOrNull()
                                        version++
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Storage Integrity Banner
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(strings.atomicActiveTitle, style = MaterialTheme.typography.labelLarge)
                        Text(
                            strings.atomicActiveSub,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            strings.safeBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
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
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    label = { Text(dlg.label()) },
                )
            },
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
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(strings.cancel) } },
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
    is Dialog.Rename -> "New name"
    else -> "Path (e.g. src/sensor.h)"
}

private fun FileResult<*>.toErrorOrNull(): String? =
    (this as? FileResult.Err)?.error?.let { "Operation failed: $it" }

/** Depth-first flatten of the tree into (node, indentDepth) pairs for a single lazy list. */
private fun flatten(nodes: List<FileNode>, depth: Int = 0): List<Pair<FileNode, Int>> =
    nodes.flatMap { listOf(it to depth) + if (it.isDirectory) flatten(it.children, depth + 1) else emptyList() }
