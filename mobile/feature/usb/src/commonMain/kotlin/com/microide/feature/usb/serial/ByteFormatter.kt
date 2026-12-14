package com.microide.feature.usb.serial

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult

/**
 * ASCII / HEX rendering for received bytes and HEX parsing for transmitted bytes (MI-121 / MI-122).
 * Pure so the display modes and the "send as hex" path are unit-testable without a device.
 */
object ByteFormatter {

    private val HEX_DIGITS = "0123456789abcdef".toCharArray()

    /** e.g. `[0x48, 0x65]` → `48 65`. */
    fun toHex(bytes: ByteArray, separator: String = " "): String =
        bytes.joinToString(separator) { byte ->
            val v = byte.toInt() and 0xFF
            "${HEX_DIGITS[v shr 4]}${HEX_DIGITS[v and 0x0F]}"
        }

    /** UTF-8 encode a text line for TX. */
    fun encodeText(text: String): ByteArray = text.encodeToByteArray()

    /** Parse a hex string (spaces / `0x` prefixes tolerated) into bytes. */
    fun encodeHex(input: String): AppResult<ByteArray> {
        val cleaned = buildString {
            for (token in input.split(' ', '\t', ',')) {
                val t = token.trim()
                if (t.isEmpty()) continue
                append(if (t.startsWith("0x") || t.startsWith("0X")) t.substring(2) else t)
            }
        }
        if (cleaned.isEmpty()) return AppResult.success(ByteArray(0))
        if (cleaned.length % 2 != 0) {
            return AppResult.failure(AppError.Validation("hex", "serial.hex_odd_length", cleaned))
        }
        val out = ByteArray(cleaned.length / 2)
        for (i in out.indices) {
            val hi = hexDigit(cleaned[i * 2])
            val lo = hexDigit(cleaned[i * 2 + 1])
            if (hi < 0 || lo < 0) {
                return AppResult.failure(AppError.Validation("hex", "serial.hex_invalid", cleaned))
            }
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return AppResult.success(out)
    }

    private fun hexDigit(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> c - 'a' + 10
        in 'A'..'F' -> c - 'A' + 10
        else -> -1
    }
}
