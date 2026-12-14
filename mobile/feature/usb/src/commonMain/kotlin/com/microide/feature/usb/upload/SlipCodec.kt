package com.microide.feature.usb.upload

/**
 * SLIP framing used by the Espressif serial bootloader (MI-123/MI-124).
 *
 * Reference: RFC 1055 octet-stuffing — END=0xC0 terminates a packet, ESC=0xDB escapes the two reserved
 * octets (ESC_END=0xDC → END, ESC_ESC=0xDD → ESC).
 *
 * Two forms are provided:
 * - [encode] / [Decoder] — self-delimiting (appends a terminating END), for command framing.
 * - [encodeRaw] / [decodeRaw] — no terminator octet, matching esptool's `read()` for the bootloader's
 *   initial SYNC, where the length is known from the response header rather than an END sentinel.
 */
object SlipCodec {

    internal const val END: Byte = 0xC0.toByte()
    internal const val ESC: Byte = 0xDB.toByte()
    internal const val ESC_END: Byte = 0xDC.toByte()
    internal const val ESC_ESC: Byte = 0xDD.toByte()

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

    /** Escapes [payload] without a trailing END (esptool `read` framing). */
    fun encodeRaw(payload: ByteArray): ByteArray {
        val out = ArrayList<Byte>(payload.size + 2)
        for (byte in payload) {
            when (byte) {
                ESC -> { out.add(ESC); out.add(ESC_ESC) }
                END -> { out.add(ESC); out.add(ESC_END) }
                else -> out.add(byte)
            }
        }
        return out.toByteArray()
    }

    /** Un-escapes a whole [packet] (no END sentinel expected). */
    fun decodeRaw(packet: ByteArray): ByteArray {
        val out = ArrayList<Byte>(packet.size)
        var escaped = false
        for (byte in packet) {
            if (escaped) {
                out.add(
                    when (byte) {
                        ESC_END -> END
                        ESC_ESC -> ESC
                        else -> byte
                    },
                )
                escaped = false
            } else {
                when (byte) {
                    ESC -> escaped = true
                    else -> out.add(byte)
                }
            }
        }
        return out.toByteArray()
    }

    /** Streaming decoder: feed transport chunks, get back each complete (END-terminated) packet. */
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
