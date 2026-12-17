package com.microide.feature.usb.monitor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.AppStrings
import com.microide.core.common.i18n.Strings
import com.microide.core.common.result.AppError
import com.microide.feature.usb.UsbActionIcons
import com.microide.feature.usb.UsbIconChip
import com.microide.feature.usb.serial.LineEnding
import com.microide.feature.usb.serial.SerialSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Obsidian Studio Serial Monitor screen (MI-122):
 * Live RX/TX dark terminal well, baud rate pills, ASCII/HEX mode, pause/clear/export,
 * bounded 5,000-line ring buffer telemetry, and sleek TX bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SerialMonitorScreen(
    monitor: SerialMonitor,
    onBack: () -> Unit,
    transportLabel: String = "Demo Loopback",
    strings: AppStrings = Strings.of(AppLanguage.UZ),
    onOpenDevices: (() -> Unit)? = null,
    session: SerialSessionState = remember { SerialSessionState() },
    connectionScope: CoroutineScope = rememberCoroutineScope(),
    bottomPadding: PaddingValues = PaddingValues(0.dp),
) {
    val ui: SerialMonitorUiState by monitor.state.collectAsState()
    val sessionState by session.state.collectAsState()

    // Connect on the app-scoped connectionScope only when disconnected, preserving baud rate & live RX across tab switches.
    LaunchedEffect(monitor) {
        if (!monitor.state.value.isConnected) {
            monitor.connect(connectionScope, session.state.value.settings)
        }
    }

    var showExport by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(strings.serialMonitorTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${ui.settings.baudRate} ${ui.settings.dataBits}${ui.settings.parity.name.first()}${ui.settings.stopBits.displayLabel} · $transportLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (onOpenDevices != null) {
                        UsbIconChip(
                            icon = UsbActionIcons.Usb,
                            contentDescription = strings.usbDevicesTitle,
                            onClick = onOpenDevices,
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            circular = false,
                            size = 34.dp,
                            iconSize = 17.dp,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                    Surface(
                        color = if (ui.isConnected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = CircleShape,
                        modifier = Modifier.padding(end = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (ui.isConnected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant),
                            )
                            Text(
                                text = ui.status.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (ui.isConnected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(bottom = bottomPadding.calculateBottomPadding() + 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ControlRow(
                settings = ui.settings,
                displayMode = ui.displayMode,
                paused = ui.paused,
                strings = strings,
                onBaud = { baud ->
                    val nextSettings = ui.settings.copy(baudRate = baud)
                    session.updateSettings(nextSettings)
                    connectionScope.launch { monitor.connect(connectionScope, nextSettings) }
                },
                onToggleMode = {
                    monitor.setDisplayMode(if (ui.displayMode == DisplayMode.ASCII) DisplayMode.HEX else DisplayMode.ASCII)
                },
                onTogglePause = { monitor.togglePause() },
                onClear = { monitor.clear() },
                onExport = { showExport = true },
            )

            // High-Contrast Dark Terminal Well
            Surface(
                color = Color(0xFF090C11),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                LogList(ui, strings)
            }

            StatusLine(ui)

            TxRow(
                text = sessionState.txText,
                mode = sessionState.txMode,
                lineEnding = sessionState.lineEnding,
                enabled = ui.isConnected,
                strings = strings,
                onText = { session.updateTxText(it) },
                onMode = { session.updateTxMode(it) },
                onLineEnding = { session.updateLineEnding(it) },
                onSend = {
                    val payload = sessionState.txText
                    if (payload.isNotEmpty()) {
                        connectionScope.launch { monitor.send(payload, sessionState.txMode, sessionState.lineEnding) }
                        session.updateTxText("")
                    }
                },
            )
        }
    }

    if (showExport) {
        AlertDialog(
            onDismissRequest = { showExport = false },
            confirmButton = { TextButton(onClick = { showExport = false }) { Text(strings.close) } },
            title = { Text(strings.exportSerialLogTitle) },
            text = { Text(monitor.export().ifEmpty { "(empty)" }, fontFamily = FontFamily.Monospace) },
        )
    }
}

@Composable
private fun ControlRow(
    settings: SerialSettings,
    displayMode: DisplayMode,
    paused: Boolean,
    strings: AppStrings,
    onBaud: (Int) -> Unit,
    onToggleMode: () -> Unit,
    onTogglePause: () -> Unit,
    onClear: () -> Unit,
    onExport: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BAUD_RATES.forEach { baud ->
            val selected = baud == settings.baudRate
            Surface(
                onClick = { onBaud(baud) },
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                shape = CircleShape,
                border = BorderStroke(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Text(
                    "$baud",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                )
            }
        }
        ActionChip(label = displayMode.name, onClick = onToggleMode)
        UsbIconChip(
            icon = if (paused) UsbActionIcons.Play else UsbActionIcons.Pause,
            contentDescription = if (paused) strings.resume else strings.pause,
            tint = if (paused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
            containerColor = if (paused) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            onClick = onTogglePause,
        )
        UsbIconChip(
            icon = UsbActionIcons.Delete,
            contentDescription = strings.clear,
            tint = MaterialTheme.colorScheme.error,
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
            onClick = onClear,
        )
        UsbIconChip(
            icon = UsbActionIcons.Export,
            contentDescription = strings.export,
            tint = MaterialTheme.colorScheme.primary,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
            onClick = onExport,
        )
    }
}

@Composable
private fun ActionChip(label: String, highlighted: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = if (highlighted) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun StatusLine(ui: SerialMonitorUiState) {
    val extra = buildString {
        append("Buffer: ${ui.entries.size} / 5,000")
        if (ui.dropped > 0) append(" · dropped: ${ui.dropped}")
        if (ui.pausedDroppedBytes > 0) append(" · ${ui.pausedDroppedBytes}B paused")
    }
    Text(
        extra,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 18.dp),
    )
}

@Composable
private fun LogList(ui: SerialMonitorUiState, strings: AppStrings) {
    if (ui.entries.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (ui.status == MonitorStatus.ERROR && ui.error != null) {
                val detail = (ui.error as? AppError.Device)?.detail ?: ui.error.code
                Text(
                    "[error] Serial port error: $detail",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFFB7185),
                )
            }
            Text(
                strings.serialListeningHint,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF64748B),
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        reverseLayout = true,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        items(ui.entries.asReversed(), key = { it.hashCode() }) { entry ->
            val body = if (ui.displayMode == DisplayMode.ASCII) entry.ascii() else entry.hex()
            val isTx = entry.direction == RxTx.TX
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Surface(
                    color = if (isTx) Color(0xFF0C334A) else Color(0xFF0A3327),
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(
                        text = entry.direction.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = if (isTx) Color(0xFF38BDF8) else Color(0xFF4ADE80),
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Text(
                    body,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = if (isTx) Color(0xFFBAE6FD) else Color(0xFFE2E8F0),
                )
            }
        }
    }
}

@Composable
private fun TxRow(
    text: String,
    mode: TxMode,
    lineEnding: LineEnding,
    enabled: Boolean,
    strings: AppStrings,
    onText: (String) -> Unit,
    onMode: (TxMode) -> Unit,
    onLineEnding: (LineEnding) -> Unit,
    onSend: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TxMode.entries.forEach { m ->
                val sel = m == mode
                Surface(
                    onClick = { onMode(m) },
                    color = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        m.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            LineEnding.entries.forEach { le ->
                val sel = le == lineEnding
                Surface(
                    onClick = { onLineEnding(le) },
                    color = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        le.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = onText,
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                placeholder = { Text(if (mode == TxMode.HEX) "e.g. 48 65 6c 6c 6f" else strings.sendCommandHint) },
            )
            Button(
                onClick = onSend,
                enabled = enabled,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(strings.send)
            }
        }
    }
}

private val BAUD_RATES = listOf(115200, 9600, 19200, 38400, 57600, 230400, 921600)
