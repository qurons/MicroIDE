package com.microide.feature.usb.serial

/**
 * Optional modem-control capability of a [SerialTransport] (offline build spec, Step 4 "USB upload").
 *
 * Bootloader entry needs it: Arduino boards reset when DTR is asserted (auto-reset capacitor), ESP32 dev
 * boards use the DTR/RTS → IO0/EN transistor pair, and ATmega32U4 boards enter Caterina after a 1200 bps
 * "touch". Transports that cannot drive the lines simply don't implement this interface; uploaders then
 * fall back to asking the user to press RESET / BOOT.
 */
interface SerialLineControl {
    suspend fun setDtr(value: Boolean): Boolean
    suspend fun setRts(value: Boolean): Boolean

    /** Changes the line baud rate of an already-open port. */
    suspend fun setBaudRate(baudRate: Int): Boolean
}

/** Convenience: the transport's line control, or null when it has none. */
val SerialTransport.lineControl: SerialLineControl? get() = this as? SerialLineControl
