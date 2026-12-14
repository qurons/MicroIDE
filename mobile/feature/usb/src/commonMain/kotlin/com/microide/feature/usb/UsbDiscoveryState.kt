package com.microide.feature.usb

import com.microide.feature.usb.model.UsbDeviceDescriptor

/**
 * Derived UI state for the discovery screen (MI-120). Kept as a pure function of (support, device list) so
 * every branch — unsupported, empty, permission-required, ready — is unit-testable without a real device.
 */
sealed interface UsbDiscoveryState {
    /** No USB Host capability on this device, or the platform cannot enumerate USB (iOS). */
    data object Unsupported : UsbDiscoveryState

    /** USB Host available but nothing is currently attached. */
    data object Empty : UsbDiscoveryState

    /** Devices are attached but at least one still needs the user to grant access. */
    data class WaitingPermission(val devices: List<UsbDeviceDescriptor>) : UsbDiscoveryState

    /** Devices are attached and accessible. */
    data class Ready(val devices: List<UsbDeviceDescriptor>) : UsbDiscoveryState
}

fun reduceUsbState(isHostSupported: Boolean, devices: List<UsbDeviceDescriptor>): UsbDiscoveryState = when {
    !isHostSupported -> UsbDiscoveryState.Unsupported
    devices.isEmpty() -> UsbDiscoveryState.Empty
    devices.any { !it.hasPermission } -> UsbDiscoveryState.WaitingPermission(devices)
    else -> UsbDiscoveryState.Ready(devices)
}
