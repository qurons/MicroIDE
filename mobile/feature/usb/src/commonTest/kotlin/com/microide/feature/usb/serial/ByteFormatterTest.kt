package com.microide.feature.usb.serial

import com.microide.core.common.result.AppResult
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ByteFormatterTest {

    @Test
    fun rendersHexWithSeparator() {
        assertEquals("48 65 0a", ByteFormatter.toHex(byteArrayOf(0x48, 0x65, 0x0A)))
        assertEquals("ff", ByteFormatter.toHex(byteArrayOf(-1)))
    }

    @Test
    fun encodesTextAsUtf8() {
        assertContentEquals("ok".encodeToByteArray(), ByteFormatter.encodeText("ok"))
    }

    @Test
    fun parsesHexToleratingSpacesAndPrefixes() {
        val result = ByteFormatter.encodeHex("48 65, 0x0A")
        assertTrue(result.isSuccess)
        assertContentEquals(byteArrayOf(0x48, 0x65, 0x0A), (result as AppResult.Success).value)
    }

    @Test
    fun rejectsOddLengthAndInvalidDigits() {
        assertTrue(ByteFormatter.encodeHex("abc") is AppResult.Failure)
        assertTrue(ByteFormatter.encodeHex("zz") is AppResult.Failure)
    }

    @Test
    fun emptyInputYieldsEmptyBytes() {
        assertEquals(0, (ByteFormatter.encodeHex("  ") as AppResult.Success).value.size)
    }
}
