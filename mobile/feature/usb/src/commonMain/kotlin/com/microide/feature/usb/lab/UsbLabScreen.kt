package com.microide.feature.usb.lab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.AppStrings
import com.microide.core.common.i18n.Strings
import com.microide.feature.usb.UsbActionIcons
import com.microide.feature.usb.UsbDeviceSource
import com.microide.feature.usb.UsbDiscoveryState
import com.microide.feature.usb.catalog.BoardIdentifier
import com.microide.feature.usb.catalog.UsbSerialChipsetCatalog
import com.microide.feature.usb.model.UsbDeviceDescriptor
import com.microide.feature.usb.model.UsbEvent
import com.microide.feature.usb.reduceUsbState
import com.microide.feature.usb.rememberUsbDeviceSource

/**
 * Obsidian Studio USB Devices discovery screen (MI-120):
 * Detects attached USB-serial controllers over OTG, classifies chipsets & likely boards,
 * and handles Android USB permission requests cleanly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsbLabScreen(
    onBack: () -> Unit,
    strings: AppStrings = Strings.of(AppLanguage.UZ),
    onConnectSerial: ((UsbDeviceDescriptor) -> Unit)? = null,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    /** App-wide source (UsbConnectionHub) so every screen sees the same devices; null = screen-scoped source. */
    sharedSource: UsbDeviceSource? = null,
) {
    val source = sharedSource ?: rememberUsbDeviceSource()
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(strings.usbDevicesTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "OTG Host · CDC-ACM / CH340 / CP210x / FTDI",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(UsbActionIcons.Back, contentDescription = strings.back)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .padding(bottom = bottomPadding.calculateBottomPadding() + 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusBanner(state, strings)
            when (state) {
                is UsbDiscoveryState.WaitingPermission -> DeviceList(state.devices, source::requestPermission, strings, onConnectSerial)
                is UsbDiscoveryState.Ready -> DeviceList(state.devices, source::requestPermission, strings, onConnectSerial)
                else -> Unit
            }
            EventLog(events)
        }
    }
}

@Composable
private fun StatusBanner(state: UsbDiscoveryState, strings: AppStrings) {
    val (title, subtitle) = when (state) {
        UsbDiscoveryState.Unsupported -> strings.usbUnsupportedTitle to strings.usbUnsupportedSub
        UsbDiscoveryState.Empty -> strings.usbWaitingTitle to strings.usbWaitingSub
        is UsbDiscoveryState.WaitingPermission -> strings.usbPermissionTitle to "${state.devices.count { !it.hasPermission }} USB"
        is UsbDiscoveryState.Ready -> "${state.devices.size} ${strings.usbReadySuffix}" to strings.openInSerialMonitor
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DeviceList(
    devices: List<UsbDeviceDescriptor>,
    onGrant: (UsbDeviceDescriptor) -> Unit,
    strings: AppStrings,
    onConnectSerial: ((UsbDeviceDescriptor) -> Unit)?,
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(devices, key = { it.name }) { device -> DeviceCard(device, onGrant, strings, onConnectSerial) }
    }
}

@Composable
private fun DeviceCard(
    device: UsbDeviceDescriptor,
    onGrant: (UsbDeviceDescriptor) -> Unit,
    strings: AppStrings,
    onConnectSerial: ((UsbDeviceDescriptor) -> Unit)?,
) {
    val chipset = UsbSerialChipsetCatalog.identify(device)
    val board = BoardIdentifier.identify(device)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (device.hasPermission) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(device.displayLabel(), style = MaterialTheme.typography.titleMedium)
                if (device.hasPermission) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = CircleShape) {
                        Text(
                            strings.authorizedBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            Text(device.id.format(), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text(
                "${chipset.vendor} · ${chipset.driverHint} · ${chipset.confidence.name.lowercase()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (board != null) {
                Text("Detected board: ${board.board}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (!device.hasPermission) {
                Button(onClick = { onGrant(device) }, shape = RoundedCornerShape(10.dp)) {
                    Text(strings.grantUsbAccess)
                }
            } else if (onConnectSerial != null) {
                Button(onClick = { onConnectSerial(device) }, shape = RoundedCornerShape(10.dp)) {
                    Text(strings.openInSerialMonitor)
                }
            }
        }
    }
}

@Composable
private fun EventLog(events: List<UsbEvent>) {
    if (events.isEmpty()) return
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("USB EVENTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
}

private const val MAX_EVENTS = 20
