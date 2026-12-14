package com.microide.feature.usb.catalog

import com.microide.feature.usb.model.UsbDeviceDescriptor

/**
 * Conservative "this is probably a <board>" hint from VID/PID alone (MI-120). A guess is never treated as
 * authoritative — board selection remains a user action (MI-042) — so the rule is deliberately narrow and
 * only covers the boards named in the MVP vertical slice. Unknown devices return null.
 */
data class BoardGuess(val board: String, val confidence: MatchConfidence)

object BoardIdentifier {

    private const val VENDOR_ESPRESSIF = 0x303A
    private const val VENDOR_ARDUINO = 0x2341

    // Espressif official VID product ids (esp_arduino / tinyusb descriptors).
    private const val PID_ESP32S3_CDC = 0x1001
    private const val PID_ESP32S3_CDC_JTAG = 0x1002

    // Arduino LLC Uno R3 (ATmega16U4 composite CDC).
    private const val PID_UNO_R3 = 0x0043

    fun identify(descriptor: UsbDeviceDescriptor): BoardGuess? {
        val id = descriptor.id
        return when {
            id.vendorId == VENDOR_ESPRESSIF && id.productId in setOf(PID_ESP32S3_CDC, PID_ESP32S3_CDC_JTAG) ->
                BoardGuess("ESP32-S3 (native USB)", MatchConfidence.EXACT)
            id.vendorId == VENDOR_ARDUINO && id.productId == PID_UNO_R3 ->
                BoardGuess("Arduino Uno R3", MatchConfidence.EXACT)
            else -> null
        }
    }
}
