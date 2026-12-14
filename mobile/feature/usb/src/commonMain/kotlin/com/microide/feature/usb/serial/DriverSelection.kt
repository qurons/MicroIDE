package com.microide.feature.usb.serial

import com.microide.feature.usb.catalog.ChipsetKind
import com.microide.feature.usb.catalog.ChipsetMatch

/**
 * Turns a MI-120 [ChipsetMatch] into a concrete serial-driver decision (MI-121). CDC-ACM devices are served
 * by the framework-only [CdcAcmSerialTransport]; vendor chipsets need chip-specific control-transfer
 * initialisation that the Android framework does not provide, so they are marked for the follow-up driver
 * work (see docs/notes/MI-121-serial.md). Keeping this as pure data makes the compatibility matrix testable.
 */
enum class SerialDriverSupport { FRAMEWORK_CDC_ACM, VENDOR_DRIVER_REQUIRED, UNSUPPORTED }

data class SerialDriverPlan(
    val support: SerialDriverSupport,
    val recommendedDriver: String,
    val note: String,
) {
    val isConnectableNow: Boolean get() = support == SerialDriverSupport.FRAMEWORK_CDC_ACM
}

object SerialDriverPlanner {

    fun plan(match: ChipsetMatch): SerialDriverPlan = when (match.kind) {
        ChipsetKind.ESPRESSIF_NATIVE_CDC, ChipsetKind.ARDUINO_CDC, ChipsetKind.CDC_ACM_GENERIC ->
            SerialDriverPlan(
                SerialDriverSupport.FRAMEWORK_CDC_ACM,
                "USB CDC-ACM (SET_LINE_CODING + bulk endpoints)",
                "Handled by the framework-only transport; no external library.",
            )
        ChipsetKind.CP210X -> vendor("Cp21xxSerialDriver")
        ChipsetKind.WCH_CH340 -> vendor("Ch34xSerialDriver")
        ChipsetKind.FTDI -> vendor("FtdiSerialDriver")
        ChipsetKind.PROLIFIC_PL2303 -> vendor("ProlificSerialDriver")
        ChipsetKind.UNKNOWN -> SerialDriverPlan(
            SerialDriverSupport.UNSUPPORTED,
            "none",
            "Device does not look like a USB serial port.",
        )
    }

    private fun vendor(driver: String) = SerialDriverPlan(
        SerialDriverSupport.VENDOR_DRIVER_REQUIRED,
        driver,
        "Needs chip-specific init (baud/control registers). Planned via usb-serial-for-android (Apache-2.0) " +
            "or a hand-written control-transfer driver — see docs/notes/MI-121-serial.md.",
    )
}
