package com.microide.feature.editor.integration

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.AppStrings
import com.microide.core.common.i18n.Strings
import com.microide.feature.editor.api.EditorRange
import com.microide.feature.editor.api.EditorTheme
import com.microide.feature.editor.engine.EditorEngine
import com.microide.feature.files.FileNode
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
import com.microide.feature.files.ProjectFileStore

/**
 * Obsidian Studio Code Editor screen (MI-031):
 * Multi-file tab strip, live Sora Editor Dark/Light theme sync, atomic Save + dirty indicator,
 * Run/Build trigger, and mobile C++ quick-symbol bar.
 */
@Composable
fun ProjectEditorScreen(
    engine: EditorEngine,
    store: ProjectFileStore,
    path: FilePath,
    darkTheme: Boolean,
    onBack: () -> Unit,
    boardLabel: String = "ESP32S3",
    strings: AppStrings = Strings.of(AppLanguage.UZ),
    onOpenFiles: (() -> Unit)? = null,
    onOpenFile: ((FilePath) -> Unit)? = null,
    onRunBuild: (() -> Unit)? = null,
    session: EditorSessionState = remember { EditorSessionState(path) },
    bottomPadding: PaddingValues = PaddingValues(0.dp),
) {
    // Workspace-scoped unsaved buffer cache so switching file tabs OR bottom-bar tabs (Code/Build/Serial)
    // immediately preserves each file's distinct content and unsaved edits.
    val unsavedBuffers by session.unsavedBuffers.collectAsState()
    val controller = remember(path.pathString) { engine.createController() }
    val binding = remember(path.pathString, controller) { EditorFileBinding(store, controller, path) }
    var dirty by remember(path.pathString) { mutableStateOf(false) }
    var message by remember(path.pathString) { mutableStateOf<String?>(null) }

    val openTabs = remember(path.pathString) {
        val tree = (store.tree() as? FileResult.Ok)?.value.orEmpty()
        val files = collectFiles(tree)
        if (files.any { it.pathString == path.pathString }) files else listOf(path) + files
    }

    LaunchedEffect(path.pathString) {
        session.setActivePath(path)
        controller.setTheme(if (darkTheme) EditorTheme.DARK else EditorTheme.LIGHT)
        val diskContent = (store.read(path) as? FileResult.Ok)?.value ?: ""
        binding.open(diskContent)
        val buffered = session.getBuffer(path)
        if (buffered != null && buffered != diskContent) {
            controller.setDocument(com.microide.feature.editor.api.EditorDocument(path.pathString, buffered))
            binding.onEditorChanged()
        }
        dirty = binding.hasUnsavedChanges()
    }
    LaunchedEffect(darkTheme, controller) {
        controller.setTheme(if (darkTheme) EditorTheme.DARK else EditorTheme.LIGHT)
    }
    DisposableEffect(path.pathString, controller) {
        controller.setOnContentChanged {
            binding.onEditorChanged()
            dirty = binding.hasUnsavedChanges()
        }
        onDispose {
            controller.setOnContentChanged(null)
            val latest = controller.currentText()
            val diskContent = (store.read(path) as? FileResult.Ok)?.value ?: ""
            if (latest != diskContent) {
                session.putBuffer(path, latest)
            } else {
                session.clearBuffer(path)
            }
            binding.release()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(bottomPadding),
    ) {
        // 1. Compact Obsidian IDE Header
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    EditorIconAction(
                        icon = if (onOpenFiles != null) EditorActionIcons.Folder else EditorActionIcons.Back,
                        contentDescription = if (onOpenFiles != null) strings.filesBtn else strings.back,
                        onClick = { (onOpenFiles ?: onBack).invoke() },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = path.name(),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$boardLabel · ${engine.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EditorIconAction(
                        icon = EditorActionIcons.Save,
                        contentDescription = strings.save,
                        tint = if (dirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        containerColor = if (dirty) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        borderColor = if (dirty) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        onClick = {
                            when (val result = binding.save()) {
                                is FileResult.Ok -> {
                                    session.clearBuffer(path)
                                    message = strings.savedMsg
                                }
                                is FileResult.Err -> message = "${result.error}"
                            }
                            dirty = binding.hasUnsavedChanges()
                        },
                    )
                    if (onRunBuild != null) {
                        EditorIconAction(
                            icon = EditorActionIcons.Play,
                            contentDescription = strings.runBtn,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            containerColor = MaterialTheme.colorScheme.primary,
                            borderColor = MaterialTheme.colorScheme.primary,
                            iconSize = 15.dp,
                            onClick = {
                                if (binding.save() is FileResult.Ok) {
                                    session.clearBuffer(path)
                                }
                                dirty = binding.hasUnsavedChanges()
                                onRunBuild()
                            },
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // 2. Multi-file Tab Strip (EDIT-FR-010)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            openTabs.forEach { tabPath ->
                val isActive = tabPath.pathString == path.pathString
                Surface(
                    onClick = { if (!isActive) onOpenFile?.invoke(tabPath) },
                    color = if (isActive) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = tabPath.name(),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if ((isActive && dirty) || (!isActive && unsavedBuffers.containsKey(tabPath.pathString))) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.tertiary),
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // 3. Sora Code Editor Canvas
        Box(Modifier.weight(1f).fillMaxWidth()) {
            engine.Content(controller, Modifier.fillMaxSize())
        }

        // 4. Diagnostics & Status Strip
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message ?: if (dirty) strings.unsavedEdits else strings.readyZeroErrors,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (dirty) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.undo,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { controller.undo() },
                )
                Text(
                    text = strings.redo,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { controller.redo() },
                )
                Text(
                    text = "UTF-8",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 5. Mobile C++ Quick Symbol Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            QUICK_SYMBOLS.forEach { (label, insertText) ->
                Surface(
                    onClick = {
                        val sel = controller.currentSelection() ?: EditorRange(
                            controller.currentText().length,
                            controller.currentText().length,
                        )
                        controller.replaceText(sel, insertText)
                        dirty = binding.hasUnsavedChanges()
                        message = null
                    },
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(7.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

private val QUICK_SYMBOLS = listOf(
    "Tab" to "  ",
    "{" to "{",
    "}" to "}",
    "(" to "(",
    ")" to ")",
    ";" to ";",
    "=" to " = ",
    "->" to "->",
    "//" to "// ",
    "#" to "#",
)

private fun collectFiles(nodes: List<FileNode>): List<FilePath> =
    nodes.flatMap { node -> if (node.isDirectory) collectFiles(node.children) else listOf(node.path) }
