package com.microide.app.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.microide.app.designsystem.MicroIdeCard
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.app.designsystem.MinTouchTarget
import com.microide.app.designsystem.ObsidianIcons
import com.microide.app.designsystem.ObsidianStatusPill
import com.microide.app.designsystem.ResponsiveBreakpoints
import com.microide.feature.project.Project
import com.microide.feature.project.ProjectTemplate
import com.microide.feature.project.ProjectTemplates

/**
 * Obsidian Studio Home Dashboard (Proposal 1 — Dark & Light):
 * Active hardware card, quick-start templates, recent sketches, studio tools grid,
 * and instant Light/Dark appearance toggle.
 */
@Composable
fun HomeScreen(
    activeBoardFqbn: String = "esp32:esp32:esp32s3",
    recentProjects: List<Project> = emptyList(),
    isDarkTheme: Boolean = true,
    onToggleTheme: () -> Unit = {},
    onFeatureClick: (String) -> Unit = {},
    onTemplateClick: (ProjectTemplate) -> Unit = {},
    onOpenRecentProject: (Project) -> Unit = {},
    bottomPadding: PaddingValues = PaddingValues(0.dp),
) {
    val spacing = MicroIdeTheme.spacing
    val boardTitle = when {
        activeBoardFqbn.contains("esp32s3", ignoreCase = true) -> "ESP32-S3 DevKitC-1"
        activeBoardFqbn.contains("uno", ignoreCase = true) -> "Arduino Uno R3"
        else -> activeBoardFqbn.substringAfterLast(':')
    }
    val boardMeta = when {
        activeBoardFqbn.contains("esp32", ignoreCase = true) -> "CDC-ACM · 303A:1001 · 115200"
        else -> "STK500v1 · 2341:0043 · 115200"
    }

    val tools = listOf(
        ToolTile("projects", "Projects", "Templates & local sketches", ObsidianIcons.Folder),
        ToolTile("files", "File Explorer", "Atomic workspace tree", ObsidianIcons.Code),
        ToolTile("devices", "USB Devices", "OTG discovery & chipset", ObsidianIcons.Usb),
        ToolTile("boards", "Board Manager", "Cores & flash options", ObsidianIcons.Chip),
        ToolTile("libraries", "Libraries", "Registry & lockfile", ObsidianIcons.Bolt),
        ToolTile("account", "Security", "Keystore & theme", ObsidianIcons.Shield),
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        val gridCols = if (ResponsiveBreakpoints.classify(maxWidth.value.toInt()).ordinal >= 1) 3 else 2
        LazyVerticalGrid(
            columns = GridCells.Fixed(gridCols),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = spacing.md,
                bottom = bottomPadding.calculateBottomPadding() + spacing.xl,
            ),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            // 1. Studio Header Bar
            item(span = { GridItemSpan(gridCols) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "MicroIDE",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "Embedded Studio · v1.0",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ObsidianStatusPill(
                            label = "USB OTG",
                            modifier = Modifier.clickable { onFeatureClick("devices") },
                        )
                        // Instant Dark / Light Toggle
                        Surface(
                            onClick = onToggleTheme,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .size(38.dp)
                                .semantics {
                                    contentDescription = if (isDarkTheme) "Switch to Light mode" else "Switch to Dark mode"
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isDarkTheme) ObsidianIcons.Sun else ObsidianIcons.Moon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Active Hardware Card
            item(span = { GridItemSpan(gridCols) }) {
                MicroIdeCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(42.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = ObsidianIcons.Chip,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = boardTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = boardMeta,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        ObsidianStatusPill(label = "READY")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onFeatureClick("build") },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(ObsidianIcons.Play, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text("  Build", style = MaterialTheme.typography.labelMedium)
                        }
                        QuickPillAction(
                            label = "Code",
                            onClick = { onFeatureClick("code_direct") },
                            modifier = Modifier.weight(1f),
                        )
                        QuickPillAction(
                            label = "Monitor",
                            onClick = { onFeatureClick("serial") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // 3. Quick Start Templates Strip
            item(span = { GridItemSpan(gridCols) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "QUICK START TEMPLATES",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "+ New sketch",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onFeatureClick("projects") },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProjectTemplates.all.forEachIndexed { idx, tpl ->
                            Surface(
                                onClick = { onTemplateClick(tpl) },
                                color = if (idx == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (idx == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = tpl.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (idx == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = tpl.defaultBoardFqbn.substringAfterLast(':').uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Recent Sketches (when present)
            if (recentProjects.isNotEmpty()) {
                item(span = { GridItemSpan(gridCols) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "RECENT SKETCHES",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        recentProjects.take(3).forEach { project ->
                            MicroIdeCard(onClick = { onOpenRecentProject(project) }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(project.name, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            project.manifest.boardFqbn ?: "arduino:avr:uno",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    ObsidianStatusPill(
                                        label = "LOCAL",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        dotColor = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Studio Modules Section Header
            item(span = { GridItemSpan(gridCols) }) {
                Text(
                    text = "STUDIO WORKSPACE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            items(tools, key = { it.id }) { tile ->
                StudioTileCard(tile = tile, onClick = { onFeatureClick(tile.id) })
            }
        }
    }
}

private data class ToolTile(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
)

@Composable
private fun QuickPillAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = 40.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun StudioTileCard(tile: ToolTile, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .semantics { contentDescription = "${tile.title}. ${tile.subtitle}" },
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = tile.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tile.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tile.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
