package com.microide.feature.usb.upload

/**
 * SLIP framing used by the Espressif serial bootloader (MI-123). Pure and unit-testable; the real
 * `EspSerialUploader` (MI-124) will build its command/response framing on top of this codec.
 *
 * Reference: RFC 1055 octet-stuffing — END=0xC0 terminates a packet, ESC=0xDB escapes the two reserved
 * octets (ESC_END=0xDC → END, ESC_ESC=0xDD → ESC).
 */
object SlipCodec {

    private const val END: Byte = 0xC0.toByte()
    private const val ESC: Byte = 0xDB.toByte()
    private const val ESC_END: Byte = 0xDC.toByte()
    private const val ESC_ESC: Byte = 0xDD.toByte()

    /** Escapes [payload] and appends a terminating END octet. */
    fun encode(payload: ByteArray): ByteArray {
        val out = ArrayList<Byte>(payload.size + 2)
        for (byte in payload) {
            when (byte) {
                ESC -> { out.add(ESC); out.add(ESC_ESC) }
                END -> { out.add(ESC); out.add(ESC_END) }
                else -> out.add(byte)
            }
        }
        out.add(END)
        return out.toByteArray()
    }

    /** Streaming decoder: feed transport chunks, get back each complete decoded packet. */
    class Decoder {
        private val frame = ArrayList<Byte>()
        private var escaped = false

        fun feed(chunk: ByteArray): List<ByteArray> {
            val packets = ArrayList<ByteArray>()
            for (byte in chunk) {
                when {
                    escaped -> {
                        frame.add(
                            when (byte) {
                                ESC_END -> END
                                ESC_ESC -> ESC
                                else -> byte // tolerate malformed escape by passing it through
                            },
                        )
                        escaped = false
                    }
                    byte == ESC -> escaped = true
                    byte == END -> if (frame.isNotEmpty()) {
                        packets.add(frame.toByteArray())
                        frame.clear()
                    }
                    else -> frame.add(byte)
                }
            }
            return packets
        }

        fun reset() {
            frame.clear()
            escaped = false
        }
    }
}
