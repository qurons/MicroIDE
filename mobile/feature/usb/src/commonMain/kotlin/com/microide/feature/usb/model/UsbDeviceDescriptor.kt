package com.microide.feature.usb.model

/**
 * Platform-independent description of an attached USB device (MI-120). This is the mobile-side view of
 * the `DeviceDescriptor` contract in TAD §10.1 — the Android USB Host API is mapped into this type and
 * the rest of the app never touches `android.hardware.usb` directly.
 *
 * [vendorName], [productName] and [serialNumber] may be null: the host only exposes them once the user
 * has granted access to the device.
 */
data class UsbDeviceDescriptor(
    val name: String,
    val id: UsbId,
    val vendorName: String?,
    val productName: String?,
    val serialNumber: String?,
    val deviceClass: Int,
    val deviceSubclass: Int,
    val deviceProtocol: Int,
    val interfaces: List<UsbInterfaceInfo>,
    val hasPermission: Boolean,
) {
    val hasCdcAcmInterface: Boolean get() = interfaces.any { it.isCdcAcm }
    val hasVendorInterface: Boolean get() = interfaces.any { it.isVendorSpecific }

    /** Short human label used when a product name is not (yet) readable. */
    fun displayLabel(): String = productName ?: "USB device ${id.format()}"
}
