package com.microide.feature.usb.serial

/**
 * Incremental byte-stream → line framer (MI-121, reused by the MI-122 Serial Monitor). It buffers raw
 * bytes across arbitrary chunk boundaries and emits one entry per newline, so partial UTF-8 sequences that
 * straddle two reads are decoded correctly. [feedRaw] returns the line bytes (for HEX display) and
 * [feed] returns decoded text (for ASCII display). [maxLineBytes] bounds memory for a device that never
 * sends a newline (backpressure / runaway-log guard).
 */
class SerialFrameDecoder(private val maxLineBytes: Int = DEFAULT_MAX_LINE_BYTES) {

    private val pending = ArrayList<Byte>()
    private val completed = ArrayList<ByteArray>()

    /** Feeds [chunk] and returns the raw bytes of each line completed by it (terminator stripped). */
    fun feedRaw(chunk: ByteArray): List<ByteArray> {
        completed.clear()
        for (byte in chunk) {
            if (byte == NEWLINE) {
                emitLine()
            } else {
                pending.add(byte)
                if (pending.size >= maxLineBytes) emitLine()
            }
        }
        return ArrayList(completed)
    }

    /** Feeds [chunk] and returns completed lines as UTF-8 text. */
    fun feed(chunk: ByteArray): List<String> = feedRaw(chunk).map { it.decodeToString() }

    /** The current unterminated partial line (for "in progress" display), or null. */
    fun pendingText(): String? =
        if (pending.isEmpty()) null else pending.toByteArray().decodeToString()

    fun reset() {
        pending.clear()
        completed.clear()
    }

    private fun emitLine() {
        val raw = ByteArray(pending.size)
        for (i in pending.indices) raw[i] = pending[i]
        pending.clear()
        val end = if (raw.isNotEmpty() && raw[raw.size - 1] == CARRIAGE_RETURN) raw.size - 1 else raw.size
        completed.add(raw.copyOf(end))
    }

    companion object {
        const val DEFAULT_MAX_LINE_BYTES = 64 * 1024
        private val NEWLINE = '\n'.code.toByte()
        private val CARRIAGE_RETURN = '\r'.code.toByte()
    }
}
