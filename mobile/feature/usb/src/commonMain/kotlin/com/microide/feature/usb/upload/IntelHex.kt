package com.microide.feature.usb.upload

/**
 * Intel HEX decoder (offline build spec: AVR builds produce `firmware.hex`). Converts the text records into
 * the flat binary image the AVR bootloaders program, starting at address 0, gaps filled with 0xFF.
 * Supports data (00), EOF (01), extended segment (02) and extended linear (04) address records.
 */
object IntelHex {

    class FormatException(message: String) : IllegalArgumentException(message)

    fun looksLikeHex(bytes: ByteArray): Boolean =
        bytes.isNotEmpty() && bytes[0] == ':'.code.toByte()

    fun decode(text: String): ByteArray {
        val chunks = ArrayList<Pair<Long, ByteArray>>()
        var base = 0L
        var maxEnd = 0L
        text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { index, line ->
            if (!line.startsWith(":")) throw FormatException("line ${index + 1}: missing ':'")
            val raw = hexToBytes(line.substring(1)) ?: throw FormatException("line ${index + 1}: bad hex")
            if (raw.size < 5) throw FormatException("line ${index + 1}: too short")
            val length = raw[0].u()
            if (raw.size != length + 5) throw FormatException("line ${index + 1}: length mismatch")
            if ((raw.sumOf { it.u() } and 0xFF) != 0) throw FormatException("line ${index + 1}: checksum")
            val address = (raw[1].u() shl 8) or raw[2].u()
            val data = raw.copyOfRange(4, 4 + length)
            when (raw[3].u()) {
                0x00 -> {
                    val start = base + address
                    chunks += start to data
                    maxEnd = maxOf(maxEnd, start + length)
                }
                0x01 -> return assemble(chunks, maxEnd)
                0x02 -> base = (((data[0].u() shl 8) or data[1].u()).toLong()) shl 4
                0x04 -> base = (((data[0].u() shl 8) or data[1].u()).toLong()) shl 16
                0x03, 0x05 -> Unit // start address records: irrelevant for flashing
                else -> throw FormatException("line ${index + 1}: unknown record type")
            }
        }
        return assemble(chunks, maxEnd)
    }

    private fun assemble(chunks: List<Pair<Long, ByteArray>>, end: Long): ByteArray {
        require(end <= MAX_IMAGE) { "HEX image too large: $end bytes" }
        val image = ByteArray(end.toInt()) { 0xFF.toByte() }
        for ((start, data) in chunks) data.copyInto(image, start.toInt())
        return image
    }

    private fun hexToBytes(s: String): ByteArray? {
        if (s.length % 2 != 0) return null
        return ByteArray(s.length / 2) { i ->
            val hi = s[2 * i].digitToIntOrNull(16) ?: return null
            val lo = s[2 * i + 1].digitToIntOrNull(16) ?: return null
            ((hi shl 4) or lo).toByte()
        }
    }

    private fun Byte.u(): Int = toInt() and 0xFF

    private const val MAX_IMAGE = 16L * 1024 * 1024
}

/** Returns the flat flash image for an AVR artifact: decodes Intel HEX, passes raw binaries through. */
internal fun FirmwareArtifact.avrImage(): ByteArray =
    if (fileName.endsWith(".hex", ignoreCase = true) || IntelHex.looksLikeHex(bytes)) {
        IntelHex.decode(bytes.decodeToString())
    } else {
        bytes
    }
