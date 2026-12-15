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
    bottomPadding: PaddingValues = PaddingValues(0.dp),
) {
    val controller = remember(path) { engine.createController() }
    val binding = remember(path, controller) { EditorFileBinding(store, controller, path) }
    var dirty by remember(path) { mutableStateOf(false) }
    var message by remember(path) { mutableStateOf<String?>(null) }

    val openTabs = remember(path) {
        val tree = (store.tree() as? FileResult.Ok)?.value.orEmpty()
        val files = collectFiles(tree)
        if (files.any { it.pathString == path.pathString }) files else listOf(path) + files
    }

    LaunchedEffect(path) {
        controller.setTheme(if (darkTheme) EditorTheme.DARK else EditorTheme.LIGHT)
        val content = (store.read(path) as? FileResult.Ok)?.value ?: ""
        binding.open(content)
        dirty = binding.hasUnsavedChanges()
    }
    LaunchedEffect(darkTheme) {
        controller.setTheme(if (darkTheme) EditorTheme.DARK else EditorTheme.LIGHT)
    }
    DisposableEffect(controller) {
        onDispose { binding.release() }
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
                    Surface(
                        onClick = { (onOpenFiles ?: onBack).invoke() },
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = if (onOpenFiles != null) strings.filesBtn else strings.back,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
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
                    Surface(
                        onClick = {
                            when (val result = binding.save()) {
                                is FileResult.Ok -> message = strings.savedMsg
                                is FileResult.Err -> message = "${result.error}"
                            }
                            dirty = binding.hasUnsavedChanges()
                        },
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = strings.save,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                    if (onRunBuild != null) {
                        Button(
                            onClick = {
                                binding.save()
                                dirty = binding.hasUnsavedChanges()
                                onRunBuild()
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Text(strings.runBtn, style = MaterialTheme.typography.labelMedium)
                        }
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
                        if (isActive && dirty) {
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
