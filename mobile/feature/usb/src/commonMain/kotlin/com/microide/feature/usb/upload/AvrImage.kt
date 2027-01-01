package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError
import com.microide.feature.usb.serial.SerialTransport
import kotlinx.coroutines.delay

/** Raw flash bytes of an AVR artifact: Intel HEX (what `arduino-cli` produces) is decoded, a `.bin` is used as is. */
internal fun FirmwareArtifact.avrImage(): ByteArray =
    try {
        if (IntelHexParser.isIntelHex(bytes)) IntelHexParser.parse(bytes) else bytes
    } catch (e: IllegalArgumentException) {
        throw UploadAbort(AppError.Validation("intel_hex", e.message ?: "Invalid Intel HEX image"))
    }

/** DTR/RTS auto-reset pulse into the bootloader, the same timing [Stk500Uploader] uses. */
internal suspend fun pulseAvrReset(transport: SerialTransport, pulseMs: Long = 100L, bootloaderWaitMs: Long = 250L) {
    runCatching {
        transport.setControlLines(dtr = false, rts = false)
        delay(pulseMs)
        transport.setControlLines(dtr = true, rts = true)
        delay(bootloaderWaitMs)
    }
}
