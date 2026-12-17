package com.microide.app.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Obsidian Studio Design System UI primitives (MI-013 / MI-161): consistent tokens, 1dp hairline borders,
 * >=48dp touch targets, screen-reader semantics, and floating navigation dock.
 */
@Composable
fun MicroIdePrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        modifier = modifier
            .heightIn(min = MinTouchTarget)
            .let { base ->
                if (accessibilityLabel != null) base.semantics { contentDescription = accessibilityLabel } else base
            },
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun MicroIdeSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .heightIn(min = MinTouchTarget)
            .let { base ->
                if (accessibilityLabel != null) base.semantics { contentDescription = accessibilityLabel } else base
            },
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun MicroIdeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        shape = RoundedCornerShape(12.dp),
        isError = errorMessage != null,
        supportingText = errorMessage?.let { msg -> { Text(msg, color = MaterialTheme.colorScheme.error) } },
        modifier = modifier
            .fillMaxWidth()
            .let { base ->
                if (errorMessage != null) base.semantics { error(errorMessage) } else base
            },
    )
}

@Composable
fun MicroIdeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val borderColor = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    val shape = RoundedCornerShape(14.dp)
    if (onClick != null) {
        Card(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            colors = colors,
            border = BorderStroke(1.dp, borderColor),
            modifier = modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
        ) {
            Column(Modifier.padding(MicroIdeTheme.spacing.lg), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
        }
    } else {
        Card(
            shape = shape,
            colors = colors,
            border = BorderStroke(1.dp, borderColor),
            modifier = modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(MicroIdeTheme.spacing.lg), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
        }
    }
}

/** Compact pill with optional live status LED dot (e.g. USB OTG, READY, SYNCED). */
@Composable
fun ObsidianStatusPill(
    label: String,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    dotColor: Color? = MaterialTheme.colorScheme.secondary,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        shape = CircleShape,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.22f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (dotColor != null) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
            )
        }
    }
}

/** Floating pill navigation dock shared across top-level Obsidian Studio destinations. */
data class DockDestination(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun ObsidianFloatingDock(
    destinations: List<DockDestination>,
    activeId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEach { dest ->
                    val selected = dest.id == activeId
                    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bg)
                            .clickable { onSelect(dest.id) }
                            .padding(vertical = 7.dp)
                            .semantics { contentDescription = dest.label },
                    ) {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(19.dp),
                        )
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = fg,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MicroIdeConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String = "Cancel",
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            if (destructive) {
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.heightIn(min = MinTouchTarget),
                ) {
                    Text(confirmLabel, style = MaterialTheme.typography.labelLarge)
                }
            } else {
                MicroIdePrimaryButton(label = confirmLabel, onClick = onConfirm)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = MinTouchTarget)) {
                Text(dismissLabel)
            }
        },
    )
}

/**
 * Obsidian Chip + </> brand emblem matching the Android/iOS launcher icon (cross-platform KMP).
 */
@Composable
fun MicroIdeBrandMark(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    val cyan = Palette.CyanDark
    val emerald = Palette.EmeraldDark
    Canvas(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.26f)),
    ) {
        val w = this.size.width
        val s = w / 108f

        // Obsidian radial background
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF1C2C46), Color(0xFF111A2B), Color(0xFF0B101A)),
                center = Offset(54f * s, 46f * s),
                radius = 68f * s,
            ),
        )

        // Scaled chip coordinates (1.22x to fill the 36dp badge crisply)
        fun x(v: Float) = ((v - 54f) * 1.22f + 54f) * s
        fun y(v: Float) = ((v - 54f) * 1.22f + 54f) * s
        fun d(v: Float) = v * 1.22f * s

        // 12 IC pins (3 per side)
        val pinR = CornerRadius(d(1.4f), d(1.4f))
        listOf(44.5f, 54f, 63.5f).forEach { c ->
            drawRoundRect(cyan, Offset(x(c - 2.1f), y(26.5f)), Size(d(4.2f), d(7.5f)), pinR)
            val botColor = if (c == 54f) emerald else cyan
            drawRoundRect(botColor, Offset(x(c - 2.1f), y(74f)), Size(d(4.2f), d(7.5f)), pinR)
            drawRoundRect(cyan, Offset(x(26.5f), y(c - 2.1f)), Size(d(7.5f), d(4.2f)), pinR)
            drawRoundRect(cyan, Offset(x(74f), y(c - 2.1f)), Size(d(7.5f), d(4.2f)), pinR)
        }

        // Outer chip body + cyan->emerald stroke
        val bodyTL = Offset(x(33f), y(33f))
        val bodySz = Size(d(42f), d(42f))
        val bodyR = CornerRadius(d(8f), d(8f))
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF1C2638), Color(0xFF111723))),
            topLeft = bodyTL,
            size = bodySz,
            cornerRadius = bodyR,
        )
        drawRoundRect(
            brush = Brush.linearGradient(listOf(cyan, Color(0xFF1E4A6B), emerald)),
            topLeft = bodyTL,
            size = bodySz,
            cornerRadius = bodyR,
            style = Stroke(width = d(1.8f)),
        )

        // Recessed die well
        drawRoundRect(
            color = Color(0xFF0B0F17),
            topLeft = Offset(x(38.5f), y(38.5f)),
            size = Size(d(31f), d(31f)),
            cornerRadius = CornerRadius(d(4.5f), d(4.5f)),
        )

        // Pin-1 emerald LED dot
        drawCircle(emerald, radius = d(1.9f), center = Offset(x(43.2f), y(43.2f)))

        // Code emblem </>
        val chevStroke = Stroke(width = d(3.1f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val leftChev = Path().apply {
            moveTo(x(48.8f), y(49.4f))
            lineTo(x(43.4f), y(54.8f))
            lineTo(x(48.8f), y(60.2f))
        }
        drawPath(leftChev, color = cyan, style = chevStroke)

        drawLine(
            color = emerald,
            start = Offset(x(56.5f), y(47.8f)),
            end = Offset(x(51.5f), y(61.8f)),
            strokeWidth = d(2.9f),
            cap = StrokeCap.Round,
        )

        val rightChev = Path().apply {
            moveTo(x(59.2f), y(49.4f))
            lineTo(x(64.6f), y(54.8f))
            lineTo(x(59.2f), y(60.2f))
        }
        drawPath(rightChev, color = cyan, style = chevStroke)
    }
}

/**
 * Compact rounded tonal icon button for row/header actions (Edit, Rename, Delete, Export, Sync).
 * Preserves full screen-reader semantics via [contentDescription].
 */
@Composable
fun ObsidianIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    size: Dp = 36.dp,
    iconSize: Dp = 17.dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = containerColor,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .size(size)
            .semantics { this.contentDescription = contentDescription },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) tint else tint.copy(alpha = 0.45f),
                modifier = Modifier.size(iconSize),
            )
        }
    }
}
