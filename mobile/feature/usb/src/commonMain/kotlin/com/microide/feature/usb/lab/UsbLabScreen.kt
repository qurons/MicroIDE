package com.microide.feature.usb.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.microide.feature.usb.UsbDiscoveryState
import com.microide.feature.usb.catalog.BoardIdentifier
import com.microide.feature.usb.catalog.UsbSerialChipsetCatalog
import com.microide.feature.usb.model.UsbDeviceDescriptor
import com.microide.feature.usb.model.UsbEvent
import com.microide.feature.usb.reduceUsbState
import com.microide.feature.usb.rememberUsbDeviceSource

/**
 * MI-120 "USB Discovery Lab": live list of attached USB devices with chipset / board classification,
 * the permission-request flow and an attach/detach event log. This is a PoC screen proving enumeration and
 * lifecycle handling, not the production device manager (MI-042 / MI-121).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsbLabScreen(onBack: () -> Unit) {
    val source = rememberUsbDeviceSource()
    val devices by source.devices.collectAsState(initial = emptyList())
    val events = remember { mutableStateListOf<UsbEvent>() }
    LaunchedEffect(source) {
        source.events.collect { event ->
            events.add(0, event)
            while (events.size > MAX_EVENTS) events.removeAt(events.lastIndex)
        }
    }
    val state = reduceUsbState(source.isHostSupported, devices)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("USB Discovery (MI-120)") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            StatusBanner(state)
            when (state) {
                is UsbDiscoveryState.WaitingPermission -> DeviceList(state.devices, source::requestPermission)
                is UsbDiscoveryState.Ready -> DeviceList(state.devices, source::requestPermission)
                else -> Unit
            }
            EventLog(events)
        }
    }
}

@Composable
private fun StatusBanner(state: UsbDiscoveryState) {
    val message = when (state) {
        UsbDiscoveryState.Unsupported -> "USB Host is not available on this device or platform."
        UsbDiscoveryState.Empty -> "No USB device detected. Connect a board over OTG."
        is UsbDiscoveryState.WaitingPermission ->
            "Grant access to ${state.devices.count { !it.hasPermission }} device(s) to read details."
        is UsbDiscoveryState.Ready -> "${state.devices.size} device(s) ready."
    }
    Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun DeviceList(devices: List<UsbDeviceDescriptor>, onGrant: (UsbDeviceDescriptor) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(devices, key = { it.name }) { device -> DeviceCard(device, onGrant) }
    }
}

@Composable
private fun DeviceCard(device: UsbDeviceDescriptor, onGrant: (UsbDeviceDescriptor) -> Unit) {
    val chipset = UsbSerialChipsetCatalog.identify(device)
    val board = BoardIdentifier.identify(device)
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(device.displayLabel(), style = MaterialTheme.typography.titleMedium)
            Text(device.id.format(), style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
            Text(
                "${chipset.vendor} · ${chipset.driverHint} · ${chipset.confidence.name.lowercase()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (board != null) {
                Text("Likely board: ${board.board}", style = MaterialTheme.typography.bodySmall)
            }
            Text(
                "Interfaces: ${device.interfaces.joinToString {
                    "cls=0x" + it.classCode.and(0xFF).toString(16).uppercase().padStart(2, '0')
                }.ifEmpty { "none" }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                if (device.hasPermission) {
                    AssistChip(onClick = {}, enabled = false, label = { Text("Authorized") })
                } else {
                    TextButton(onClick = { onGrant(device) }) { Text("Grant access") }
                }
            }
        }
    }
}

@Composable
private fun EventLog(events: List<UsbEvent>) {
    if (events.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text("Events", style = MaterialTheme.typography.titleSmall)
        events.forEach { event ->
            val label = when (event) {
                is UsbEvent.Attached -> "attached: ${event.deviceName}"
                is UsbEvent.Detached -> "detached: ${event.deviceName}"
                is UsbEvent.PermissionResult ->
                    "permission ${if (event.granted) "granted" else "denied"}: ${event.deviceName}"
            }
            Text(label, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
    }
}

private const val MAX_EVENTS = 20
