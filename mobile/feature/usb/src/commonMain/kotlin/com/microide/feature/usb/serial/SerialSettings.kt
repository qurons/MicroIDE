package com.microide.feature.usb.serial

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult

/**
 * Serial line configuration (MI-121). Maps directly onto the CDC-ACM `SET_LINE_CODING` fields and the
 * equivalent control registers of the vendor chipsets, so it is the single source of truth the UI, the
 * framework transport and (later) the vendor drivers all agree on. Values are validated, never thrown,
 * returning [AppResult] via [validate] so bad input surfaces as a typed error (MI-011).
 */
enum class Parity(val code: Int) { NONE(0), ODD(1), EVEN(2) }

enum class StopBits(val code: Int, val displayLabel: String) { ONE(0, "1"), TWO(1, "2") }

data class SerialSettings(
    val baudRate: Int,
    val dataBits: Int,
    val parity: Parity,
    val stopBits: StopBits,
) {
    companion object {
        /** Most Arduino / ESP32 examples default to these. */
        val DEFAULT = SerialSettings(115200, 8, Parity.NONE, StopBits.ONE)

        /** Baud rates supported by typical USB-serial bridges (subset, ascending). */
        val SUPPORTED_BAUD_RATES = listOf(
            300, 1200, 2400, 4800, 9600, 19200, 38400, 57600, 115200, 230400, 460800, 921600, 1_000_000, 2_000_000,
        )

        fun validate(settings: SerialSettings): AppResult<SerialSettings> {
            if (settings.baudRate <= 0) {
                return AppResult.failure(AppError.Validation("baudRate", "serial.baud_rate", "must be positive"))
            }
            if (settings.dataBits !in 5..8) {
                return AppResult.failure(AppError.Validation("dataBits", "serial.data_bits", "must be 5..8"))
            }
            return AppResult.success(settings)
        }
    }
}
