package com.microide.feature.build.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Expected values were produced by running the esp8266 core's `elf2bin.py` algorithm on the same input. */
class Esp8266ImageTest {

    private val eboot = testElf(
        0x4010F004,
        listOf(
            Triple(".text", 0x4010F000L, ByteArray(40) { (it + 1).toByte() }),
            Triple(".rodata", 0x3FFF0000L, "boot".encodeToByteArray()),
        ),
    )

    private val app = testElf(
        0x40100004,
        listOf(
            Triple(".irom0.text", 0x40201010L, ByteArray(100) { 0x11 }),
            Triple(".text", 0x40100000L, ByteArray(33) { 0x22 }),
            Triple(".data", 0x3FFE8000L, ByteArray(7) { 0x33 }),
            Triple(".rodata", 0x3FFE8100L, "rodata!!".encodeToByteArray()),
        ),
    )

    @Test
    fun crcMatchesEboot() {
        assertEquals(0x9B63D02CL, Esp8266ImageBuilder.crc8266("123456789".encodeToByteArray()))
    }

    @Test
    fun imageMatchesElf2binLayout() {
        val image = Esp8266ImageBuilder("dio", "40", "4M").build(eboot, app)
        assertEquals(4288, image.size)
        // eboot header: magic, 2 segments, DIO, 40 MHz | 4 MB << 4, entry.
        assertEquals(listOf(0xE9, 2, 2, 0x40, 0x04, 0xF0, 0x10, 0x40), image.take(8).map { it.toInt() and 0xFF })
        // eboot padded with 0xAA up to 0x1000.
        assertEquals(0xAA, image[4095].toInt() and 0xFF)
        // App header at 0x1000; .text1 is absent so 4 segments.
        assertEquals("e904024004001040", image.copyOfRange(4096, 4104).joinToString("") { "%02x".format(it.toInt() and 0xFF) })
        assertEquals(4288L, u32(image, Esp8266ImageBuilder.CRC_SIZE_OFFSET))
        assertEquals(0x33BE7073L, u32(image, Esp8266ImageBuilder.CRC_VALUE_OFFSET))
    }

    @Test
    fun oversizedEbootIsRejected() {
        val big = testElf(0x4010F000, listOf(Triple(".text", 0x4010F000L, ByteArray(5000))))
        assertFailsWith<IllegalArgumentException> { Esp8266ImageBuilder().build(big, app) }
    }

    @Test
    fun headerCodes() {
        assertEquals(3, Esp8266ImageBuilder.modeCode("dout"))
        assertEquals(15, Esp8266ImageBuilder.freqCode("80m"))
        assertEquals(2, Esp8266ImageBuilder.sizeCode("1MB"))
    }

    private fun u32(b: ByteArray, at: Int): Long =
        (0 until 4).fold(0L) { acc, i -> acc or ((b[at + i].toLong() and 0xFF) shl (8 * i)) }
}
