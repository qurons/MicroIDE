package com.microide.feature.usb.model

/**
 * Lifecycle events emitted by a [com.microide.feature.usb.UsbDeviceSource] (MI-120).
 *
 * These carry only device names and grant outcomes — never serial payloads, serial numbers or other
 * sensitive identifiers — so they are safe to surface in the discovery log and (later) structured logs.
 */
sealed interface UsbEvent {
    val deviceName: String

    /** A matching device was plugged in (ACTION_USB_DEVICE_ATTACHED). */
    data class Attached(override val deviceName: String) : UsbEvent

    /** A previously present device was unplugged (ACTION_USB_DEVICE_DETACHED). */
    data class Detached(override val deviceName: String) : UsbEvent

    /**
     * Result of a permission request. [granted] is false when the user denied access, which the UI must
     * handle without re-prompting in a loop (acceptance: "permission denied ... to'g'ri boshqariladi").
     */
    data class PermissionResult(override val deviceName: String, val granted: Boolean) : UsbEvent
}
