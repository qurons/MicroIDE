package com.microide.feature.usb.upload

import com.microide.feature.usb.serial.SerialTransport
import com.microide.feature.usb.serial.lineControl
import kotlinx.coroutines.delay

/** Bootloader entry helpers shared by the AVR uploaders. */
internal object AvrReset {
    /**
     * Auto-reset as avrdude's `arduino`/`wiring` programmers do: release DTR/RTS for 250 ms, then assert them;
     * the falling edge through the 100 nF capacitor resets the MCU into its bootloader.
     * Returns false when the transport cannot drive the lines (user must press RESET).
     */
    suspend fun pulse(transport: SerialTransport): Boolean {
        val lines = transport.lineControl ?: return false
        lines.setDtr(false)
        lines.setRts(false)
        delay(250)
        lines.setDtr(true)
        lines.setRts(true)
        delay(50)
        return true
    }
}
