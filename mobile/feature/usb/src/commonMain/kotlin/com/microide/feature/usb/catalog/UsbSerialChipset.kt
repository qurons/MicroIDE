package com.microide.feature.usb.catalog

import com.microide.feature.usb.model.UsbDeviceDescriptor
import com.microide.feature.usb.model.UsbId

/**
 * Known USB-serial chipset families relevant to Arduino / ESP boards (MI-120). The table is intentionally
 * VID-first: many boards use a whole vendor's product range for the same driver, and Android's bundled
 * serial drivers are selected by vendor anyway. Unknown devices still classify via the CDC-ACM class.
 *
 * This is discovery metadata only — it does not open the device or claim the interface (that is MI-121).
 */
enum class ChipsetKind {
    CP210X,
    WCH_CH340,
    FTDI,
    PROLIFIC_PL2303,
    ESPRESSIF_NATIVE_CDC,
    ARDUINO_CDC,
    CDC_ACM_GENERIC,
    UNKNOWN,
}

enum class MatchConfidence { EXACT, INFERRED, NONE }

data class ChipsetMatch(
    val kind: ChipsetKind,
    val vendor: String,
    val driverHint: String,
    val confidence: MatchConfidence,
) {
    val isSerialCandidate: Boolean get() = kind != ChipsetKind.UNKNOWN
}

object UsbSerialChipsetCatalog {

    private const val VENDOR_SILICON_LABS = 0x10AC
    private const val VENDOR_WCH = 0x1A86
    private const val VENDOR_FTDI = 0x0403
    private const val VENDOR_PROLIFIC = 0x067B
    private const val VENDOR_ESPRESSIF = 0x303A
    private const val VENDOR_ARDUINO_2341 = 0x2341
    private const val VENDOR_ARDUINO_2A03 = 0x2A03

    /**
     * Classify [descriptor]. Order: exact vendor/product table, then a CDC-ACM class fallback for
     * composite devices (Arduino, ESP32-S3 native USB), otherwise unknown.
     */
    fun identify(descriptor: UsbDeviceDescriptor): ChipsetMatch {
        val vid = descriptor.id.vendorId
        return when (vid) {
            VENDOR_SILICON_LABS -> ChipsetMatch(
                ChipsetKind.CP210X, "Silicon Labs", "CP210x (Cp21xxSerialDriver)", MatchConfidence.EXACT,
            )
            VENDOR_WCH -> ChipsetMatch(
                ChipsetKind.WCH_CH340, "WCH", "CH340/CH341/CH9102 (Ch34xSerialDriver)", MatchConfidence.EXACT,
            )
            VENDOR_FTDI -> ChipsetMatch(
                ChipsetKind.FTDI, "FTDI", "FT232/FT2232 (FtdiSerialDriver)", MatchConfidence.EXACT,
            )
            VENDOR_PROLIFIC -> ChipsetMatch(
                ChipsetKind.PROLIFIC_PL2303, "Prolific", "PL2303 (ProlificSerialDriver)", MatchConfidence.EXACT,
            )
            VENDOR_ESPRESSIF -> ChipsetMatch(
                ChipsetKind.ESPRESSIF_NATIVE_CDC, "Espressif", "ESP32-S3/S2 built-in USB-CDC", MatchConfidence.EXACT,
            )
            VENDOR_ARDUINO_2341, VENDOR_ARDUINO_2A03 -> ChipsetMatch(
                ChipsetKind.ARDUINO_CDC, "Arduino", "ATmega16U4/8U2 USB-CDC", MatchConfidence.EXACT,
            )
            else -> if (descriptor.hasCdcAcmInterface) {
                ChipsetMatch(
                    ChipsetKind.CDC_ACM_GENERIC, "USB-IF", "USB CDC-ACM (generic serial)", MatchConfidence.INFERRED,
                )
            } else {
                ChipsetMatch(
                    ChipsetKind.UNKNOWN, "Unknown", "No known serial driver match", MatchConfidence.NONE,
                )
            }
        }
    }

    /** Convenience for callers that only have raw numbers (e.g. a fake device in tests). */
    fun identify(vendorId: Int, productId: Int, hasCdcAcm: Boolean = false): ChipsetMatch =
        identify(
            UsbDeviceDescriptor(
                name = "stub",
                id = UsbId(vendorId, productId),
                vendorName = null,
                productName = null,
                serialNumber = null,
                deviceClass = 0,
                deviceSubclass = 0,
                deviceProtocol = 0,
                interfaces = if (hasCdcAcm) listOf(CDC_ACM_INTERFACE) else emptyList(),
                hasPermission = true,
            ),
        )

    private val CDC_ACM_INTERFACE = com.microide.feature.usb.model.UsbInterfaceInfo(
        id = 0,
        classCode = com.microide.feature.usb.model.UsbInterfaceInfo.CLASS_COMMUNICATION,
        subclassCode = com.microide.feature.usb.model.UsbInterfaceInfo.SUBCLASS_ACM,
        protocolCode = 0,
        endpointCount = 1,
    )
}
