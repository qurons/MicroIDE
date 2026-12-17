package com.microide.feature.build.local

/**
 * Kotlin port of the esp8266 Arduino core's `tools/elf2bin.py` (core 3.x): produces the single flash image
 * written at offset 0x0.
 *
 * Layout:
 * ```
 * 0x0000  eboot image  (.text, .rodata of bootloaders/eboot/eboot.elf), padded with 0xAA to 4096 bytes
 * 0x1000  app image    (.irom0.text, .text, .text1, .data, .rodata of the sketch ELF)
 * ```
 * Each image is an ESP8266 v1 image: 8-byte header (`0xE9`, segment count, flash mode, freq | size << 4,
 * entry point) followed by `<addr><size><data>` segments, zero padded so that the XOR checksum byte (seeded
 * with 0xEF) ends on a 16-byte boundary. Finally the eboot CRC (custom CRC-32, see [crc8266]) of the whole
 * file and the file length are stored at 0x1010 / 0x1014, which eboot checks before booting.
 */
class Esp8266ImageBuilder(
    private val flashMode: String = "dio",
    private val flashFreq: String = "40",
    private val flashSize: String = "4M",
) {
    fun build(ebootElf: ByteArray, appElf: ByteArray): ByteArray {
        val out = Buffer8266()
        writeImage(out, ElfFile(ebootElf), EBOOT_SECTIONS, padTo = EBOOT_SIZE, name = "eboot")
        writeImage(out, ElfFile(appElf), APP_SECTIONS, padTo = 0, name = "sketch")
        val raw = out.toByteArray()
        require(raw.size > CRC_VALUE_OFFSET + 4) { "image too small for the eboot CRC" }
        storeWord(raw, CRC_SIZE_OFFSET, 0)
        storeWord(raw, CRC_VALUE_OFFSET, 0)
        val crc = crc8266(raw)
        storeWord(raw, CRC_SIZE_OFFSET, raw.size.toLong())
        storeWord(raw, CRC_VALUE_OFFSET, crc)
        return raw
    }

    private fun writeImage(out: Buffer8266, elf: ElfFile, sectionNames: List<String>, padTo: Int, name: String) {
        // elf2bin.py asks objdump for each section and fails when one is missing; sections that the linker
        // dropped because they are empty are skipped here instead (the segment count reflects that).
        val segments = sectionNames.mapNotNull { section -> elf.sections.firstOrNull { it.name == section && it.data.isNotEmpty() } }
        require(segments.isNotEmpty()) { "$name: none of ${sectionNames.joinToString()} found in the ELF" }
        val start = out.size
        val entry = elf.entry
        out.write(
            byteArrayOf(
                MAGIC.toByte(),
                segments.size.toByte(),
                modeCode(flashMode).toByte(),
                (freqCode(flashFreq) + 16 * sizeCode(flashSize)).toByte(),
            ),
        )
        out.writeWord(entry)
        var checksum = CHECKSUM_SEED
        for (segment in segments) {
            out.writeWord(segment.address)
            out.writeWord(segment.data.size.toLong())
            out.write(segment.data)
            for (b in segment.data) checksum = checksum xor (b.toInt() and 0xFF)
        }
        var total = out.size - start + 1
        while (total and 15 != 0) {
            out.write(byteArrayOf(0))
            total++
        }
        out.write(byteArrayOf(checksum.toByte()))
        if (padTo != 0) {
            require(total + 8 <= padTo) { "$name image is too big: ${total + 8} bytes, limit $padTo" }
            while (total < padTo) {
                out.write(byteArrayOf(0xAA.toByte()))
                total++
            }
        }
    }

    companion object {
        const val MAGIC = 0xE9
        const val CHECKSUM_SEED = 0xEF
        const val EBOOT_SIZE = 4096
        const val CRC_SIZE_OFFSET = 4096 + 16
        const val CRC_VALUE_OFFSET = 4096 + 16 + 4
        val EBOOT_SECTIONS = listOf(".text", ".rodata")
        val APP_SECTIONS = listOf(".irom0.text", ".text", ".text1", ".data", ".rodata")

        fun modeCode(mode: String): Int = when (mode.lowercase()) {
            "qio" -> 0
            "qout" -> 1
            "dio" -> 2
            "dout" -> 3
            else -> throw IllegalArgumentException("unknown flash mode '$mode'")
        }

        fun freqCode(freq: String): Int = when (freq.lowercase().removeSuffix("m")) {
            "40" -> 0
            "26" -> 1
            "20" -> 2
            "80" -> 15
            else -> throw IllegalArgumentException("unknown flash frequency '$freq'")
        }

        fun sizeCode(size: String): Int = when (size.uppercase().removeSuffix("B")) {
            "512K" -> 0
            "256K" -> 1
            "1M" -> 2
            "2M" -> 3
            "4M" -> 4
            "8M" -> 8
            "16M" -> 9
            else -> throw IllegalArgumentException("unknown flash size '$size'")
        }

        /** eboot's CRC: CRC-32 polynomial 0x04C11DB7, init 0xFFFFFFFF, bits fed LSB-first, no reflection/xor-out. */
        fun crc8266(data: ByteArray): Long {
            var crc = 0xFFFFFFFFL
            for (value in data) {
                val byte = value.toInt() and 0xFF
                var mask = 1
                while (mask <= 0x80) {
                    var bit = (crc and 0x80000000L) != 0L
                    if (byte and mask != 0) bit = !bit
                    crc = (crc shl 1) and 0xFFFFFFFFL
                    if (bit) crc = crc xor 0x04C11DB7L
                    mask = mask shl 1
                }
            }
            return crc and 0xFFFFFFFFL
        }

        private fun storeWord(raw: ByteArray, offset: Int, value: Long) {
            for (i in 0 until 4) raw[offset + i] = ((value shr (8 * i)) and 0xFF).toByte()
        }
    }
}

private class Buffer8266 {
    private var bytes = ByteArray(64 * 1024)
    var size = 0
        private set

    fun write(data: ByteArray) {
        ensure(size + data.size)
        data.copyInto(bytes, size)
        size += data.size
    }

    fun writeWord(value: Long) = write(ByteArray(4) { ((value shr (8 * it)) and 0xFF).toByte() })

    private fun ensure(capacity: Int) {
        if (capacity > bytes.size) bytes = bytes.copyOf(maxOf(capacity, bytes.size * 2))
    }

    fun toByteArray(): ByteArray = bytes.copyOf(size)
}
