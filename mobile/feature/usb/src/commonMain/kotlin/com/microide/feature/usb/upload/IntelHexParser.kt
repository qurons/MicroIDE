package com.microide.feature.usb.upload

/**
 * Pure-Kotlin Intel HEX (`:LLAAAATT...CC`) decoder for AVR `.hex` firmware artifacts (P0-04).
 *
 * `arduino-cli` compiles AVR sketches (Arduino Uno/Nano/Mega/etc.) to ASCII Intel HEX records rather
 * than raw flash binaries. Flashing ASCII Intel HEX bytes directly over STK500 corrupts flash memory;
 * this parser verifies every record's checksum and decodes the image into contiguous raw flash bytes
 * (0xFF-padded across gaps) ready for STK500v1 page programming.
 */
object IntelHexParser {

    /** Returns true when [bytes] starts with an Intel HEX record marker (`:`) after optional whitespace. */
    fun isIntelHex(bytes: ByteArray): Boolean {
        for (b in bytes) {
            val ch = b.toInt() and 0xFF
            if (ch == ' '.code || ch == '\t'.code || ch == '\r'.code || ch == '\n'.code) continue
            return ch == ':'.code
        }
        return false
    }

    /**
     * Parses an Intel HEX text buffer into a raw binary flash image starting at address 0.
     * Supports record types 00 (Data), 01 (EOF), 02 (Extended Segment), 04 (Extended Linear),
     * and ignores 03/05 (Start Address). Throws [IllegalArgumentException] on malformed lines or bad checksums.
     */
    fun parse(bytes: ByteArray): ByteArray {
        val text = bytes.decodeToString()
        val segments = mutableListOf<Pair<Int, ByteArray>>()
        var baseAddress = 0
        var maxEnd = 0
        var sawEof = false

        text.lineSequence().forEachIndexed { lineIdx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEachIndexed
            require(line.startsWith(":")) { "Intel HEX line ${lineIdx + 1}: missing ':' prefix" }
            val hex = line.substring(1)
            require(hex.length >= 10 && hex.length % 2 == 0) {
                "Intel HEX line ${lineIdx + 1}: truncated record"
            }

            val recordBytes = ByteArray(hex.length / 2) { i ->
                val hi = hexDigit(hex[i * 2], lineIdx + 1)
                val lo = hexDigit(hex[i * 2 + 1], lineIdx + 1)
                ((hi shl 4) or lo).toByte()
            }

            // Two's complement checksum: sum of all record bytes including checksum must be 0 mod 256
            var sum = 0
            for (b in recordBytes) sum = (sum + (b.toInt() and 0xFF)) and 0xFF
            require(sum == 0) { "Intel HEX line ${lineIdx + 1}: checksum mismatch" }

            val byteCount = recordBytes[0].toInt() and 0xFF
            require(recordBytes.size == byteCount + 5) {
                "Intel HEX line ${lineIdx + 1}: expected ${byteCount + 5} bytes, found ${recordBytes.size}"
            }
            val addr = ((recordBytes[1].toInt() and 0xFF) shl 8) or (recordBytes[2].toInt() and 0xFF)
            val type = recordBytes[3].toInt() and 0xFF

            when (type) {
                0x00 -> {
                    val data = recordBytes.copyOfRange(4, 4 + byteCount)
                    val absAddr = baseAddress + addr
                    require(absAddr >= 0) { "Intel HEX line ${lineIdx + 1}: negative address" }
                    segments += absAddr to data
                    val end = absAddr + data.size
                    if (end > maxEnd) maxEnd = end
                }
                0x01 -> {
                    sawEof = true
                }
                0x02 -> {
                    require(byteCount == 2) { "Intel HEX line ${lineIdx + 1}: invalid type 02 length" }
                    val seg = ((recordBytes[4].toInt() and 0xFF) shl 8) or (recordBytes[5].toInt() and 0xFF)
                    baseAddress = seg shl 4
                }
                0x04 -> {
                    require(byteCount == 2) { "Intel HEX line ${lineIdx + 1}: invalid type 04 length" }
                    val upper = ((recordBytes[4].toInt() and 0xFF) shl 8) or (recordBytes[5].toInt() and 0xFF)
                    baseAddress = upper shl 16
                }
                0x03, 0x05 -> {
                    // Start segment / linear address — informational only for bootloader flashing
                }
                else -> throw IllegalArgumentException("Intel HEX line ${lineIdx + 1}: unsupported record type 0x${type.toString(16)}")
            }
        }

        require(sawEof) { "Intel HEX image missing EOF (:00000001FF) record" }
        require(maxEnd > 0) { "Intel HEX image contains no data records" }
        require(maxEnd <= MAX_AVR_FLASH_BYTES) { "Intel HEX image exceeds maximum supported flash size ($maxEnd B)" }

        val image = ByteArray(maxEnd) { 0xFF.toByte() }
        for ((offset, data) in segments) {
            data.copyInto(image, destinationOffset = offset)
        }
        return image
    }

    private fun hexDigit(c: Char, lineNumber: Int): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> c - 'a' + 10
        in 'A'..'F' -> c - 'A' + 10
        else -> throw IllegalArgumentException("Intel HEX line $lineNumber: invalid hex character '$c'")
    }

    private const val MAX_AVR_FLASH_BYTES = 512 * 1024 // 512 KiB ceiling (ATmega2560 = 256 KiB)
}
