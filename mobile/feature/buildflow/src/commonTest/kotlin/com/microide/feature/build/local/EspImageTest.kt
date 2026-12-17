package com.microide.feature.build.local

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EspImageTest {

    private fun elf(entry: Long, sections: List<Triple<String, Long, ByteArray>>) = testElf(entry, sections)

    /** Deterministic stand-in for SHA-256 (format test only). */
    private val fakeSha: (ByteArray) -> ByteArray = { data -> ByteArray(32) { i -> (data.size + i * 7 + data.sumOf { it.toInt() }).toByte() } }

    @Test
    fun ramOnlyImageHasHeaderSegmentsChecksumAndDigest() {
        val iram = ByteArray(10) { (it + 1).toByte() }
        val image = EspImageBuilder(EspImageTarget.forMcu("esp32", "dio", "40m", "4MB"), fakeSha)
            .build(elf(0x40080400, listOf(Triple(".iram0.text", 0x40080000L, iram))))

        assertEquals(0xE9, image[0].toInt() and 0xFF)
        assertEquals(1, image[1].toInt())
        assertEquals(2, image[2].toInt()) // DIO
        assertEquals(0x20, image[3].toInt() and 0xFF) // 4MB | 40m
        assertEquals(0x40080400L, readU32(image, 4))
        assertEquals(0xEE, image[8].toInt() and 0xFF)
        assertEquals(1, image[23].toInt()) // hash appended
        assertEquals(0x40080000L, readU32(image, 24))
        assertEquals(12L, readU32(image, 28)) // padded to 4
        val body = image.copyOfRange(0, image.size - 32)
        assertEquals(0, body.size % 16)
        var checksum = 0xEF
        for (i in 32 until 44) checksum = checksum xor (image[i].toInt() and 0xFF)
        assertEquals(checksum, body.last().toInt() and 0xFF)
        assertContentEquals(fakeSha(body), image.copyOfRange(image.size - 32, image.size))
    }

    @Test
    fun flashSegmentsAre64KAlignedAndGapsFilledWithRamData() {
        val drom = ByteArray(0x200) { 0x11 }
        val irom = ByteArray(0x100) { 0x22 }
        val dram = ByteArray(0x20000) { 0x33 }
        val image = EspImageBuilder(EspImageTarget.forMcu("esp32s3", "dio", "80m", "8MB"), fakeSha).build(
            elf(
                0x40375000,
                listOf(
                    Triple(".flash.rodata", 0x3C020020L, drom),
                    Triple(".flash.text", 0x42000020L, irom),
                    Triple(".dram0.data", 0x3FC88000L, dram),
                ),
            ),
        )
        // Walk segments and check every flash segment satisfies (fileOffset % 64K) == (vaddr % 64K).
        var pos = 24
        var flashSeen = 0
        repeat(image[1].toInt()) {
            val addr = readU32(image, pos)
            val len = readU32(image, pos + 4).toInt()
            val dataPos = pos + 8
            if (addr in 0x3C000000L until 0x3E000000L || addr in 0x42000000L until 0x44000000L) {
                assertEquals(addr % 0x10000, (dataPos % 0x10000).toLong(), "flash segment 0x${addr.toString(16)} misaligned")
                flashSeen++
            }
            pos = dataPos + len
        }
        assertEquals(2, flashSeen)
        assertEquals(9, image[12].toInt()) // ESP32-S3 chip id
        assertTrue(image[1] > 3, "RAM data was split to fill the alignment gap")
    }

    @Test
    fun partitionTableMatchesGenEsp32partLayout() {
        val csv = """
            # Name,   Type, SubType, Offset,  Size, Flags
            nvs,      data, nvs,     0x9000,  0x5000,
            otadata,  data, ota,     0xe000,  0x2000,
            app0,     app,  ota_0,   0x10000, 0x140000,
            app1,     app,  ota_1,   0x150000,0x140000,
            spiffs,   data, spiffs,  0x290000,0x160000,
            coredump, data, coredump,0x3F0000,0x10000,
        """.trimIndent()
        val entries = PartitionTable.parse(csv)
        assertEquals(6, entries.size)
        assertEquals(PartitionTable.Entry("app0", 0x00, 0x10, 0x10000, 0x140000), entries[2])
        assertEquals(0x10000, PartitionTable.firstApp(entries)?.offset)
        val bin = PartitionTable.toBinary(entries) { ByteArray(16) { 0x5A } }
        assertEquals(0xC00, bin.size)
        assertEquals(0xAA, bin[0].toInt() and 0xFF); assertEquals(0x50, bin[1].toInt())
        assertEquals("nvs", bin.copyOfRange(12, 15).decodeToString())
        assertEquals(0xEB, bin[6 * 32].toInt() and 0xFF)
        assertEquals(0x5A, bin[6 * 32 + 16].toInt())
        assertEquals(0xFF, bin[7 * 32].toInt() and 0xFF)
    }

    private fun readU32(b: ByteArray, at: Int): Long =
        (0..3).fold(0L) { acc, i -> acc or ((b[at + i].toLong() and 0xFF) shl (8 * i)) }
}
