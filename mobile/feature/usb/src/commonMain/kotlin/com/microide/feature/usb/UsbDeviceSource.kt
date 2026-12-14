package com.microide.feature.usb

import com.microide.feature.usb.model.UsbDeviceDescriptor
import com.microide.feature.usb.model.UsbEvent
import kotlinx.coroutines.flow.Flow

/**
 * Platform abstraction over USB Host discovery (MI-120). The Android implementation wraps
 * `android.hardware.usb.UsbManager` and the ATTACHED/DETACHED/permission broadcasts; iOS returns an
 * unsupported source (ADR-0001, Android-first). UI and domain code depend only on this interface so the
 * discovery logic can be tested with a fake source (TAD §14 "USB adapter tests with fake transport").
 */
interface UsbDeviceSource {
    /** False when the device has no USB Host support or the platform cannot enumerate USB (e.g. iOS). */
    val isHostSupported: Boolean

    /** Re-emits the full attached-device list on every attach, detach or permission change. */
    val devices: Flow<List<UsbDeviceDescriptor>>

    /** Attach / detach / permission-grant lifecycle events. */
    val events: Flow<UsbEvent>

    /** Ask the user to grant access to [device]. No-op if already granted or unsupported. */
    fun requestPermission(device: UsbDeviceDescriptor)
}
