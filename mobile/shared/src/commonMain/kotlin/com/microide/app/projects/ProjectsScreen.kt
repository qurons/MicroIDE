package com.microide.app.projects

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.microide.app.designsystem.EmptyState
import com.microide.app.designsystem.MicroIdeCard
import com.microide.app.designsystem.MicroIdeConfirmDialog
import com.microide.app.designsystem.MicroIdePrimaryButton
import com.microide.app.designsystem.MicroIdeSecondaryButton
import com.microide.app.designsystem.MicroIdeTextField
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.app.designsystem.ObsidianIconAction
import com.microide.app.designsystem.ObsidianIcons
import com.microide.app.designsystem.ObsidianStatusPill
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.AppStrings
import com.microide.core.common.i18n.Strings
import com.microide.core.common.result.AppResult
import com.microide.core.common.time.EpochClock
import com.microide.feature.files.FileNode
import com.microide.feature.files.FileResult
import com.microide.feature.files.ProjectFileStore
import com.microide.feature.project.Project
import com.microide.feature.project.ProjectArchiveCodec
import com.microide.feature.project.ProjectNameValidator
import com.microide.feature.project.ProjectRepository
import com.microide.feature.project.ProjectTemplate
import com.microide.feature.project.ProjectTemplates
import com.microide.feature.sync.ConflictResolution
import com.microide.feature.sync.SyncConflict
import com.microide.feature.sync.SyncState
import kotlinx.coroutines.launch

/**
 * Obsidian Studio Projects screen (MI-020 / MI-022 / MI-023 / MI-024 / MI-141):
 * Create sketches from templates, open recent local projects, export verified ZIP archives,
 * trigger Cloud Sync, and resolve two-sided sync conflicts explicitly via [SyncConflictDialog].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
    repository: ProjectRepository,
    fileStore: ProjectFileStore,
    clock: EpochClock = EpochClock.System,
    onOpenProject: (Project) -> Unit,
    onBack: () -> Unit,
    strings: AppStrings = Strings.of(AppLanguage.UZ),
    onSyncProjects: (suspend () -> SyncState)? = null,
    activeConflict: SyncConflict? = null,
    onResolveConflict: (String, ConflictResolution) -> Unit = { _, _ -> },
    bottomPadding: PaddingValues = PaddingValues(0.dp),
) {
    val scope = rememberCoroutineScope()
    var projects by remember { mutableStateOf(repository.listRecent()) }
    var newName by remember { mutableStateOf("") }
    var selectedTemplate by remember { mutableStateOf<ProjectTemplate?>(ProjectTemplates.Blink) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<Project?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var localConflict by remember { mutableStateOf<SyncConflict?>(null) }
    var seq by remember { mutableStateOf(projects.size + 1) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(strings.projectsTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${projects.size} ${strings.localSketchesSuffix}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(ObsidianIcons.Back, contentDescription = strings.back)
                    }
                },
                actions = {
                    if (onSyncProjects != null) {
                        ObsidianIconAction(
                            icon = ObsidianIcons.Sync,
                            contentDescription = if (syncing) strings.syncing else strings.syncCloud,
                            enabled = !syncing,
                            onClick = {
                                if (!syncing) {
                                    syncing = true
                                    scope.launch {
                                        when (val st = onSyncProjects()) {
                                            SyncState.UpToDate -> statusMessage = "Cloud sync complete (up to date)"
                                            is SyncState.Offline -> statusMessage = "Cloud sync offline: ${st.message}"
                                            is SyncState.Conflicts -> {
                                                localConflict = st.conflicts.firstOrNull()
                                                statusMessage = "Sync conflict requires your choice"
                                            }
                                            else -> statusMessage = "Sync finished"
                                        }
                                        syncing = false
                                    }
                                }
                            },
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    }
                },
            )
        },
    ) { padding ->
        val spacing = MicroIdeTheme.spacing
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = spacing.sm,
                bottom = bottomPadding.calculateBottomPadding() + spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            statusMessage?.let { msg ->
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        )
                    }
                }
            }

            item {
                MicroIdeCard {
                    Text(strings.newSketchHeading, style = MaterialTheme.typography.titleMedium)
                    MicroIdeTextField(
                        value = newName,
                        onValueChange = {
                            newName = it
                            validationError = null
                        },
                        label = strings.sketchNameHint,
                        errorMessage = validationError,
                    )
                    Text(
                        strings.starterTemplateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProjectTemplates.all.forEach { tpl ->
                            val selected = selectedTemplate?.id == tpl.id
                            Surface(
                                onClick = { selectedTemplate = tpl },
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                    Text(
                                        tpl.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        tpl.defaultBoardFqbn.substringAfterLast(':'),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    MicroIdePrimaryButton(
                        label = strings.createSketchBtn,
                        onClick = {
                            when (val valid = ProjectNameValidator.validate(newName)) {
                                is AppResult.Failure -> validationError = "Enter a valid project name (1–80 chars, no slashes)"
                                is AppResult.Success -> {
                                    val id = "proj-${seq++}"
                                    val now = clock.nowMillis()
                                    val tpl = selectedTemplate
                                    val result = if (tpl != null) {
                                        ProjectTemplates.instantiate(repository, fileStore, tpl, id, valid.value, tpl.defaultBoardFqbn, now)
                                    } else {
                                        repository.create(id, valid.value, "arduino:avr:uno", null, now)
                                    }
                                    when (result) {
                                        is AppResult.Success -> {
                                            newName = ""
                                            validationError = null
                                            projects = repository.listRecent()
                                        }
                                        is AppResult.Failure -> validationError = result.error.code
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    )
                }
            }

            item {
                Text(
                    strings.recentWorkspacesLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (projects.isEmpty()) {
                item {
                    EmptyState(
                        title = strings.noSketchesTitle,
                        message = strings.noSketchesMsg,
                    )
                }
            } else {
                items(projects, key = { it.id }) { project ->
                    MicroIdeCard(
                        onClick = {
                            repository.open(project.id, clock.nowMillis())
                            projects = repository.listRecent()
                            onOpenProject(project)
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(project.name, style = MaterialTheme.typography.titleMedium)
                                project.manifest.boardFqbn?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            ObsidianStatusPill(
                                label = "LOCAL",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                dotColor = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        ) {
                            ObsidianIconAction(
                                icon = ObsidianIcons.Code,
                                contentDescription = strings.openIdeBtn,
                                tint = MaterialTheme.colorScheme.primary,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                onClick = {
                                    repository.open(project.id, clock.nowMillis())
                                    projects = repository.listRecent()
                                    onOpenProject(project)
                                },
                            )
                            ObsidianIconAction(
                                icon = ObsidianIcons.Archive,
                                contentDescription = strings.exportZipBtn,
                                tint = MaterialTheme.colorScheme.onSurface,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                onClick = {
                                    val filesMap = collectFileBytes(fileStore)
                                    when (val zip = ProjectArchiveCodec.exportZip(project.manifest, filesMap)) {
                                        is AppResult.Success -> statusMessage = "${project.name}.zip (${zip.value.size} B, ${filesMap.size + 1} files)"
                                        is AppResult.Failure -> statusMessage = "ZIP: ${zip.error.code}"
                                    }
                                },
                            )
                            ObsidianIconAction(
                                icon = ObsidianIcons.Delete,
                                contentDescription = strings.delete,
                                tint = MaterialTheme.colorScheme.error,
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                                onClick = { pendingDelete = project },
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        MicroIdeConfirmDialog(
            title = "${strings.deleteProjectTitle} ${target.name}?",
            message = strings.deleteProjectMsg,
            confirmLabel = strings.delete,
            dismissLabel = strings.cancel,
            onConfirm = {
                repository.delete(target.id)
                projects = repository.listRecent()
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }

    (activeConflict ?: localConflict)?.let { conflict ->
        SyncConflictDialog(
            conflict = conflict,
            onChoose = { resolution ->
                onResolveConflict(conflict.projectId, resolution)
                localConflict = null
                statusMessage = "Resolved conflict (${resolution.name})"
            },
        )
    }
}

/** Explicit user resolution dialog for two-sided cloud sync conflicts (MI-141 — never auto-overwrites). */
@Composable
fun SyncConflictDialog(
    conflict: SyncConflict,
    onChoose: (ConflictResolution) -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Sync conflict: ${conflict.local.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MicroIdeTheme.spacing.sm)) {
                Text(
                    "Both local and server copies changed since version ${conflict.baseVersion}. Choose which version to keep:",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text("Local (${conflict.local.content.length} chars) vs Server v${conflict.remote.version} (${conflict.remote.content.length} chars)")
            }
        },
        confirmButton = {
            MicroIdePrimaryButton(label = "Keep local", onClick = { onChoose(ConflictResolution.KEEP_LOCAL) })
        },
        dismissButton = {
            MicroIdeSecondaryButton(label = "Keep server", onClick = { onChoose(ConflictResolution.KEEP_REMOTE) })
        },
    )
}

private fun collectFileBytes(store: ProjectFileStore): Map<String, ByteArray> {
    val tree = (store.tree() as? FileResult.Ok)?.value ?: return emptyMap()
    val out = linkedMapOf<String, ByteArray>()
    fun walk(nodes: List<FileNode>) {
        for (node in nodes) {
            if (node.isDirectory) {
                walk(node.children)
            } else {
                val text = (store.read(node.path) as? FileResult.Ok)?.value ?: continue
                out[node.path.pathString] = text.encodeToByteArray()
            }
        }
    }
    walk(tree)
    return out
}
