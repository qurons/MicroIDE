package com.microide.app.projects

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.microide.app.designsystem.EmptyState
import com.microide.app.designsystem.MicroIdeCard
import com.microide.app.designsystem.MicroIdeConfirmDialog
import com.microide.app.designsystem.MicroIdePrimaryButton
import com.microide.app.designsystem.MicroIdeSecondaryButton
import com.microide.app.designsystem.MicroIdeTextField
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.core.common.result.AppResult
import com.microide.core.common.time.EpochClock
import com.microide.feature.files.ProjectFileStore
import com.microide.feature.project.Project
import com.microide.feature.project.ProjectNameValidator
import com.microide.feature.project.ProjectRepository
import com.microide.feature.project.ProjectTemplate
import com.microide.feature.project.ProjectTemplates
import com.microide.feature.sync.ConflictResolution
import com.microide.feature.sync.SyncConflict

/**
 * Projects management screen (MI-020 / MI-022 / MI-024): create a project (blank or from a starter
 * template), list recent projects in most-recently-opened order (PROJ-FR-010), open into the workspace,
 * delete with confirmation, and surface a [SyncConflictDialog] when cloud sync reports conflicts (MI-141).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
    repository: ProjectRepository,
    fileStore: ProjectFileStore,
    clock: EpochClock = EpochClock.System,
    onOpenProject: (Project) -> Unit,
    onBack: () -> Unit,
    activeConflict: SyncConflict? = null,
    onResolveConflict: (String, ConflictResolution) -> Unit = { _, _ -> },
) {
    var projects by remember { mutableStateOf(repository.listRecent()) }
    var newName by remember { mutableStateOf("") }
    var selectedTemplate by remember { mutableStateOf<ProjectTemplate?>(ProjectTemplates.Blink) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<Project?>(null) }
    var seq by remember { mutableStateOf(projects.size + 1) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Projects") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        val spacing = MicroIdeTheme.spacing
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            MicroIdeTextField(
                value = newName,
                onValueChange = {
                    newName = it
                    validationError = null
                },
                label = "New project name",
                errorMessage = validationError,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                ProjectTemplates.all.forEach { tpl ->
                    FilterChip(
                        selected = selectedTemplate?.id == tpl.id,
                        onClick = { selectedTemplate = tpl },
                        label = { Text(tpl.title) },
                    )
                }
            }
            MicroIdePrimaryButton(
                label = "Create project",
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
                modifier = Modifier.fillMaxWidth(),
            )

            if (projects.isEmpty()) {
                EmptyState(
                    title = "No projects yet",
                    message = "Create your first microcontroller sketch from a template above.",
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    items(projects, key = { it.id }) { project ->
                        MicroIdeCard(
                            onClick = {
                                repository.open(project.id, clock.nowMillis())
                                projects = repository.listRecent()
                                onOpenProject(project)
                            },
                        ) {
                            Text(project.name, style = MaterialTheme.typography.titleMedium)
                            project.manifest.boardFqbn?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                MicroIdeSecondaryButton(
                                    label = "Open",
                                    onClick = {
                                        repository.open(project.id, clock.nowMillis())
                                        projects = repository.listRecent()
                                        onOpenProject(project)
                                    },
                                )
                                TextButton(onClick = { pendingDelete = project }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        MicroIdeConfirmDialog(
            title = "Delete ${target.name}?",
            message = "This removes the project from your local workspace.",
            confirmLabel = "Delete",
            onConfirm = {
                repository.delete(target.id)
                projects = repository.listRecent()
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }

    activeConflict?.let { conflict ->
        SyncConflictDialog(
            conflict = conflict,
            onChoose = { resolution -> onResolveConflict(conflict.projectId, resolution) },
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
