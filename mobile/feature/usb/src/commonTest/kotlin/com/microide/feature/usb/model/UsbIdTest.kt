package com.microide.feature.usb.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class UsbIdTest {

    @Test
    fun formatsLowercasePaddedVidPid() {
        assertEquals("1a86:7523", UsbId(0x1A86, 0x7523).format())
        assertEquals("0000:0000", UsbId(0x0000, 0x0000).format())
        assertEquals("ffff:0001", UsbId(0xFFFF, 0x0001).format())
    }

    @Test
    fun toStringMatchesFormat() {
        val id = UsbId(0x0403, 0x6001)
        assertEquals(id.format(), id.toString())
    }

    @Test
    fun rejectsOutOfRangeValues() {
        assertFailsWith<IllegalArgumentException> { UsbId(0x10000, 0) }
        assertFailsWith<IllegalArgumentException> { UsbId(0, -1) }
    }
}
