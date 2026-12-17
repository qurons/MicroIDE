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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.microide.app.auth.AvatarPalette
import com.microide.app.designsystem.MicroIdeBrandMark
import com.microide.app.designsystem.MicroIdeCard
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.app.designsystem.MinTouchTarget
import com.microide.app.designsystem.ObsidianIcons
import com.microide.app.designsystem.ObsidianStatusPill
import com.microide.app.designsystem.ResponsiveBreakpoints
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.AppStrings
import com.microide.core.common.i18n.Strings
import com.microide.core.common.profile.UserProfile
import com.microide.feature.catalog.BoardDefinitions
import com.microide.feature.project.Project
import com.microide.feature.project.ProjectTemplate
import com.microide.feature.project.ProjectTemplates
import com.microide.feature.usb.catalog.UsbSerialChipsetCatalog
import com.microide.feature.usb.model.UsbDeviceDescriptor

/**
 * Obsidian Studio Home Dashboard (Dark & Light, UZ / RU / EN):
 * Top bar with User Profile Avatar, instant Language pill, Light/Dark toggle, active hardware card,
 * quick-start templates, recent sketches, and studio workspace tools grid.
 */
@Composable
fun HomeScreen(
    activeBoardFqbn: String = "esp32:esp32:esp32s3",
    connectedUsbDevice: UsbDeviceDescriptor? = null,
    recentProjects: List<Project> = emptyList(),
    userProfile: UserProfile = UserProfile(),
    language: AppLanguage = AppLanguage.UZ,
    strings: AppStrings = Strings.of(language),
    isDarkTheme: Boolean = true,
    onToggleTheme: () -> Unit = {},
    onCycleLanguage: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onFeatureClick: (String) -> Unit = {},
    onTemplateClick: (ProjectTemplate) -> Unit = {},
    onOpenRecentProject: (Project) -> Unit = {},
    bottomPadding: PaddingValues = PaddingValues(0.dp),
) {
    val spacing = MicroIdeTheme.spacing
    val boardSpec = BoardDefinitions.findById(activeBoardFqbn)
    val boardTitle = boardSpec?.name ?: activeBoardFqbn.substringAfterLast(':')
    val boardMeta = when {
        connectedUsbDevice != null -> {
            val chip = UsbSerialChipsetCatalog.identify(connectedUsbDevice).kind.name
            "$chip · ${connectedUsbDevice.id.format()} · ${boardSpec?.upload?.speed ?: 115200}"
        }
        boardSpec != null -> "${boardSpec.build.mcu} · ${boardSpec.flashDisplay} · ${boardSpec.upload.speed}"
        else -> "Select target board"
    }
    val usbBadgeLabel = when {
        connectedUsbDevice == null -> "NO USB"
        connectedUsbDevice.hasPermission -> strings.readyBadge
        else -> "GRANT USB"
    }
    val avatarColor = AvatarPalette[userProfile.avatarColorIndex.coerceIn(AvatarPalette.indices)]

    val tools = listOf(
        ToolTile("projects", strings.tileProjectsTitle, strings.tileProjectsSub, ObsidianIcons.Folder),
        ToolTile("files", strings.tileFilesTitle, strings.tileFilesSub, ObsidianIcons.Code),
        ToolTile("devices", strings.tileUsbTitle, strings.tileUsbSub, ObsidianIcons.Usb),
        ToolTile("boards", strings.tileBoardsTitle, strings.tileBoardsSub, ObsidianIcons.Chip),
        ToolTile("libraries", strings.tileLibrariesTitle, strings.tileLibrariesSub, ObsidianIcons.Bolt),
        ToolTile("account", strings.tileProfileTitle, strings.tileProfileSub, ObsidianIcons.User),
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
            // 1. Studio Header Bar with Language Pill, Theme Toggle, and Profile Avatar
            item(span = { GridItemSpan(gridCols) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MicroIdeBrandMark(size = 38.dp)
                        Column {
                            Text(
                                text = "MicroIDE",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = strings.appSubtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        // Quick UZ / RU / EN language switcher pill
                        Surface(
                            onClick = onCycleLanguage,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.semantics { contentDescription = "Language ${language.shortLabel}" },
                        ) {
                            Text(
                                text = language.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                        // Instant Dark / Light Toggle
                        Surface(
                            onClick = onToggleTheme,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .size(36.dp)
                                .semantics {
                                    contentDescription = if (isDarkTheme) "Switch to Light mode" else "Switch to Dark mode"
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isDarkTheme) ObsidianIcons.Sun else ObsidianIcons.Moon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                        // User Profile Avatar Circle
                        Surface(
                            onClick = onOpenProfile,
                            color = avatarColor,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(36.dp)
                                .semantics { contentDescription = strings.profileTitle },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = userProfile.initials(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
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
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = boardTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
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
                        ObsidianStatusPill(
                            label = usbBadgeLabel,
                            containerColor = when {
                                connectedUsbDevice?.hasPermission == true -> MaterialTheme.colorScheme.secondaryContainer
                                connectedUsbDevice != null -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = when {
                                connectedUsbDevice?.hasPermission == true -> MaterialTheme.colorScheme.onSecondaryContainer
                                connectedUsbDevice != null -> MaterialTheme.colorScheme.onTertiaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            dotColor = when {
                                connectedUsbDevice?.hasPermission == true -> MaterialTheme.colorScheme.secondary
                                connectedUsbDevice != null -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.outline
                            },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onFeatureClick("build") },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(ObsidianIcons.Play, contentDescription = null, modifier = Modifier.size(13.dp))
                            Text("  ${strings.actionBuild}", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        QuickPillAction(
                            label = strings.actionCode,
                            onClick = { onFeatureClick("code_direct") },
                            modifier = Modifier.weight(1f),
                        )
                        QuickPillAction(
                            label = strings.actionMonitor,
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
                            text = strings.quickStartTemplates,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = strings.newSketchLink,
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

            // 4. Recent Sketches
            if (recentProjects.isNotEmpty()) {
                item(span = { GridItemSpan(gridCols) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = strings.recentSketches,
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
                    text = strings.studioWorkspace,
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
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
