package com.microide.feature.usb.model

/**
 * Normalised view of one USB interface descriptor (MI-120). Mirrors the fields of
 * `android.hardware.usb.UsbInterface` that matter for identifying a serial device, so the catalog and
 * board heuristics stay platform-independent and unit-testable.
 */
data class UsbInterfaceInfo(
    val id: Int,
    val classCode: Int,
    val subclassCode: Int,
    val protocolCode: Int,
    val endpointCount: Int,
) {
    /** USB Communications Device Class (0x02) with Abstract Control Model subclass (0x02). */
    val isCdcAcm: Boolean
        get() = classCode == CLASS_COMMUNICATION && subclassCode == SUBCLASS_ACM

    /** Vendor-specific class (0xFF) — the usual shape of CH340/CP210x/FTDI proprietary serial. */
    val isVendorSpecific: Boolean
        get() = classCode == CLASS_VENDOR_SPECIFIC

    companion object {
        const val CLASS_COMMUNICATION = 0x02
        const val CLASS_DATA = 0x0A
        const val CLASS_VENDOR_SPECIFIC = 0xFF
        const val SUBCLASS_ACM = 0x02
        const val PROTOCOL_AT_COMMANDS = 0x01
    }
}
