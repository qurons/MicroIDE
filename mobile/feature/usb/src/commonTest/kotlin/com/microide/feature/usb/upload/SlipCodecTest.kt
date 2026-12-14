package com.microide.feature.usb.upload

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class SlipCodecTest {

    private val END = 0xC0.toByte()

    @Test
    fun escapesReservedOctetsAndTerminates() {
        val encoded = SlipCodec.encode(byteArrayOf(0x01, END, 0xDB.toByte(), 0x02))
        // 01, then END→(ESC,ESC_END), then ESC→(ESC,ESC_ESC), then 02, then terminating END
        assertContentEquals(
            byteArrayOf(0x01, 0xDB.toByte(), 0xDC.toByte(), 0xDB.toByte(), 0xDD.toByte(), 0x02, END),
            encoded,
        )
    }

    @Test
    fun roundTripsArbitraryPayload() {
        val payload = ByteArray(256) { it.toByte() } // includes both 0xDB and 0xC0
        val decoder = SlipCodec.Decoder()
        val decoded = decoder.feed(SlipCodec.encode(payload))
        assertEquals(1, decoded.size)
        assertContentEquals(payload, decoded[0])
    }

    @Test
    fun decodesPacketSplitAcrossChunks() {
        val payload = byteArrayOf(0x0A, 0x0B)
        val encoded = SlipCodec.encode(payload)
        val decoder = SlipCodec.Decoder()
        // All bytes except the terminating END, then the END in a second chunk.
        assertEquals(0, decoder.feed(encoded.copyOfRange(0, encoded.size - 1)).size)
        val second = decoder.feed(encoded.copyOfRange(encoded.size - 1, encoded.size))
        assertEquals(1, second.size)
        assertContentEquals(payload, second[0])
    }
}
