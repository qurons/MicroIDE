package com.microide.feature.usb.serial

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SerialFrameDecoderTest {

    private fun bytes(s: String) = s.encodeToByteArray()

    @Test
    fun emitsCompleteLinesAndKeepsPartial() {
        val decoder = SerialFrameDecoder()
        assertEquals(listOf("hello", "world"), decoder.feed(bytes("hello\nworld\n")))
        // trailing "partial" has no newline yet
        val out = decoder.feed(bytes("partial"))
        assertEquals(emptyList(), out)
        assertEquals("partial", decoder.pendingText())
    }

    @Test
    fun reconstructsLineSplitAcrossChunks() {
        val decoder = SerialFrameDecoder()
        assertEquals(emptyList(), decoder.feed(bytes("he")))
        assertEquals(emptyList(), decoder.feed(bytes("ll")))
        assertEquals(listOf("hello"), decoder.feed(bytes("o\n")))
        assertNull(decoder.pendingText())
    }

    @Test
    fun stripsCarriageReturnBeforeNewline() {
        val decoder = SerialFrameDecoder()
        assertEquals(listOf("crlf"), decoder.feed(bytes("crlf\r\n")))
    }

    @Test
    fun decodesMultibyteUtf8AcrossChunks() {
        val decoder = SerialFrameDecoder()
        val encoded = bytes("é\n") // 0xC3 0xA9 0x0A
        assertEquals(emptyList(), decoder.feed(encoded.copyOfRange(0, 1))) // first byte of é
        assertEquals(listOf("é"), decoder.feed(encoded.copyOfRange(1, encoded.size)))
    }

    @Test
    fun capsUnboundedLineAtMaxBytes() {
        val decoder = SerialFrameDecoder(maxLineBytes = 4)
        val emitted = decoder.feed(bytes("abcdefgh")) // no newline, exceeds cap
        assertEquals(listOf("abcd", "efgh"), emitted.map { it.take(4) })
        assertEquals(2, emitted.size)
    }

    @Test
    fun resetClearsPending() {
        val decoder = SerialFrameDecoder()
        decoder.feed(bytes("dangling"))
        decoder.reset()
        assertNull(decoder.pendingText())
    }
}
