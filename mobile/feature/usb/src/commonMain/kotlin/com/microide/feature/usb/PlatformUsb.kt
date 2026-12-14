package com.microide.feature.usb

import androidx.compose.runtime.Composable
import com.microide.feature.usb.model.UsbDeviceDescriptor
import com.microide.feature.usb.model.UsbEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Creates the platform USB device source, bound to the current composition lifecycle (Android registers /
 * unregisters its broadcast receivers on dispose). iOS returns an [UnsupportedUsbDeviceSource].
 */
@Composable
expect fun rememberUsbDeviceSource(): UsbDeviceSource

/** Placeholder used where USB Host enumeration is unavailable (iOS, or a device without OTG). */
class UnsupportedUsbDeviceSource : UsbDeviceSource {
    override val isHostSupported: Boolean = false
    override val devices: Flow<List<UsbDeviceDescriptor>> = emptyFlow()
    override val events: Flow<UsbEvent> = emptyFlow()
    override fun requestPermission(device: UsbDeviceDescriptor) = Unit
}
