package com.microide.feature.usb.serial

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class LineEndingTest {

    @Test
    fun noneLeavesPayloadUnchanged() {
        val payload = byteArrayOf(1, 2, 3)
        assertContentEquals(payload, LineEnding.NONE.appendTo(payload))
    }

    @Test
    fun appendsConfiguredTerminator() {
        val payload = byteArrayOf('h'.code.toByte())
        assertContentEquals(byteArrayOf('h'.code.toByte(), '\n'.code.toByte()), LineEnding.LF.appendTo(payload))
        assertContentEquals(byteArrayOf('h'.code.toByte(), '\r'.code.toByte()), LineEnding.CR.appendTo(payload))
        assertContentEquals(
            byteArrayOf('h'.code.toByte(), '\r'.code.toByte(), '\n'.code.toByte()),
            LineEnding.CRLF.appendTo(payload),
        )
    }

    @Test
    fun labelsAreStable() {
        assertEquals(4, LineEnding.entries.size)
        assertEquals("\\r\\n (CRLF)", LineEnding.CRLF.label)
    }
}
