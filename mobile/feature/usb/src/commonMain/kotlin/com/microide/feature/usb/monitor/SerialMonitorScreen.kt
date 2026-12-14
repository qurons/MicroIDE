package com.microide.feature.usb.monitor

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.microide.feature.usb.serial.EchoLoopbackTransport
import com.microide.feature.usb.serial.LineEnding
import com.microide.feature.usb.serial.SerialSettings
import kotlinx.coroutines.launch

/**
 * MI-122 "Serial Monitor Lab": live RX/TX log with timestamp, ASCII/HEX display, baud selection,
 * pause/resume, clear and export, plus a TX input with line-ending control.
 *
 * The PoC runs against [EchoLoopbackTransport] so the full loop is exercisable in-app without hardware;
 * production connects a real `CdcAcmSerialTransport` for a chosen device (MI-121 hardware step).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SerialMonitorScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val monitor = remember { SerialMonitor(EchoLoopbackTransport()) }
    val ui: SerialMonitorUiState by monitor.state.collectAsState()

    LaunchedEffect(Unit) { monitor.connect(scope, SerialSettings.DEFAULT) }

    var txText by remember { mutableStateOf("") }
    var txMode by remember { mutableStateOf(TxMode.TEXT) }
    var lineEnding by remember { mutableStateOf(LineEnding.LF) }
    var showExport by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Serial Monitor (MI-122)") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
                actions = {
                    AssistChip(onClick = {}, enabled = false, label = { Text(ui.status.name.lowercase()) })
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ControlRow(
                settings = ui.settings,
                displayMode = ui.displayMode,
                paused = ui.paused,
                onBaud = { baud -> scope.launch { monitor.connect(scope, ui.settings.copy(baudRate = baud)) } },
                onToggleMode = {
                    monitor.setDisplayMode(if (ui.displayMode == DisplayMode.ASCII) DisplayMode.HEX else DisplayMode.ASCII)
                },
                onTogglePause = { monitor.togglePause() },
                onClear = { monitor.clear() },
                onExport = { showExport = true },
            )
            StatusLine(ui)
            LogList(ui, Modifier.weight(1f))
            TxRow(
                text = txText,
                mode = txMode,
                lineEnding = lineEnding,
                enabled = ui.isConnected,
                onText = { txText = it },
                onMode = { txMode = it },
                onLineEnding = { lineEnding = it },
                onSend = {
                    if (txText.isNotEmpty()) {
                        scope.launch { monitor.send(txText, txMode, lineEnding) }
                        txText = ""
                    }
                },
            )
        }
    }

    if (showExport) {
        AlertDialog(
            onDismissRequest = { showExport = false },
            confirmButton = { TextButton(onClick = { showExport = false }) { Text("Close") } },
            title = { Text("Export log") },
            text = { Text(monitor.export().ifEmpty { "(empty)" }, fontFamily = FontFamily.Monospace) },
        )
    }
}

@Composable
private fun ControlRow(
    settings: SerialSettings,
    displayMode: DisplayMode,
    paused: Boolean,
    onBaud: (Int) -> Unit,
    onToggleMode: () -> Unit,
    onTogglePause: () -> Unit,
    onClear: () -> Unit,
    onExport: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BAUD_RATES.forEach { baud ->
            FilterChip(selected = baud == settings.baudRate, onClick = { onBaud(baud) }, label = { Text("$baud") })
        }
        OutlinedButton(onClick = onToggleMode) { Text(displayMode.name) }
        OutlinedButton(onClick = onTogglePause) { Text(if (paused) "Resume" else "Pause") }
        OutlinedButton(onClick = onClear) { Text("Clear") }
        OutlinedButton(onClick = onExport) { Text("Export") }
    }
}

@Composable
private fun StatusLine(ui: SerialMonitorUiState) {
    val extra = buildString {
        if (ui.dropped > 0) append(" · ${ui.dropped} dropped")
        if (ui.pausedDroppedBytes > 0) append(" · ${ui.pausedDroppedBytes}B while paused")
    }
    Text(
        "${ui.settings.baudRate} ${ui.settings.dataBits}${ui.settings.parity.name.first()}${ui.settings.stopBits.code}" +
            extra,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun LogList(ui: SerialMonitorUiState, modifier: Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        reverseLayout = true,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(ui.entries.asReversed(), key = { it.hashCode() }) { entry ->
            val body = if (ui.displayMode == DisplayMode.ASCII) entry.ascii() else entry.hex()
            Text(
                "${entry.direction.name.lowercase()}> $body",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = if (entry.direction == RxTx.TX) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun TxRow(
    text: String,
    mode: TxMode,
    lineEnding: LineEnding,
    enabled: Boolean,
    onText: (String) -> Unit,
    onMode: (TxMode) -> Unit,
    onLineEnding: (LineEnding) -> Unit,
    onSend: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TxMode.entries.forEach { m ->
                FilterChip(selected = m == mode, onClick = { onMode(m) }, label = { Text(m.name) })
            }
            LineEnding.entries.forEach { le ->
                FilterChip(selected = le == lineEnding, onClick = { onLineEnding(le) }, label = { Text(le.label) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = onText,
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text(if (mode == TxMode.HEX) "e.g. 48 65 6c 6c 6f" else "message") },
            )
            TextButton(onClick = onSend, enabled = enabled) { Text("Send") }
        }
    }
}

private val BAUD_RATES = listOf(9600, 19200, 38400, 57600, 115200, 230400, 921600)
