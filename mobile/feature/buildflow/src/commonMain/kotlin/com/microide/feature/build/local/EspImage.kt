package com.microide.feature.build.local

/** Target parameters for [EspImageBuilder] (mirrors esptool `--chip/--flash_mode/--flash_freq/--flash_size`). */
data class EspImageTarget(
    val chipId: Int,
    /** Address ranges mapped from flash through the MMU (IROM/DROM); these need 64 KiB alignment. */
    val flashRanges: List<LongRange>,
    val flashMode: String = "dio",
    val flashFreq: String = "80m",
    val flashSize: String = "4MB",
) {
    companion object {
        fun forMcu(mcu: String, flashMode: String, flashFreq: String, flashSize: String): EspImageTarget = when (mcu) {
            "esp32" -> EspImageTarget(
                chipId = 0,
                flashRanges = listOf(0x3F400000L until 0x3F800000L, 0x400D0000L until 0x40400000L),
                flashMode = flashMode, flashFreq = flashFreq, flashSize = flashSize,
            )
            "esp32s3" -> EspImageTarget(
                chipId = 9,
                flashRanges = listOf(0x3C000000L until 0x3E000000L, 0x42000000L until 0x44000000L),
                flashMode = flashMode, flashFreq = flashFreq, flashSize = flashSize,
            )
            "esp32c3" -> EspImageTarget(
                chipId = 5,
                flashRanges = listOf(0x3C000000L until 0x3C800000L, 0x42000000L until 0x42800000L),
                flashMode = flashMode, flashFreq = flashFreq, flashSize = flashSize,
            )
            else -> throw IllegalArgumentException("no ESP image layout for '$mcu'")
        }
    }
}

/**
 * Kotlin port of esptool's `elf2image` for ESP32 / ESP32-S3 / ESP32-C3 (image format v1 with the 16-byte
 * extended header). Produces the same layout as esptool 4.x:
 *
 * - 8-byte header (`0xE9`, segment count, flash mode, size|freq, entry) + extended header (chip id, hash flag).
 * - Flash-mapped (IROM/DROM) segments are placed so that `(file offset + 8) % 64 KiB == vaddr % 64 KiB`,
 *   filling the gaps with pieces of RAM segments (or zero padding segments) exactly like esptool.
 * - XOR checksum byte at the 16-byte boundary, then the SHA-256 of the whole image.
 * - Optional ELF SHA-256 written into the app descriptor at [elfShaOffset] (`--elf-sha256-offset 0xb0`).
 */
class EspImageBuilder(private val target: EspImageTarget, private val sha256: (ByteArray) -> ByteArray) {

    private class Segment(var address: Long, var data: ByteArray)

    fun build(elfBytes: ByteArray, elfShaOffset: Int? = null): ByteArray {
        val elf = ElfFile(elfBytes)
        val merged = mergeAdjacent(elf.loadableSections().map { Segment(it.address, it.data) })
        val flash = merged.filter { isFlash(it.address) }.sortedBy { it.address }.toMutableList()
        val ram = merged.filter { !isFlash(it.address) }.toMutableList()
        flash.zipWithNext().forEach { (a, b) ->
            require(a.address / IROM_ALIGN != b.address / IROM_ALIGN) {
                "segments 0x${a.address.toString(16)} and 0x${b.address.toString(16)} share a 64 KiB flash page"
            }
        }

        val out = Buffer()
        out.write(byteArrayOf(MAGIC.toByte(), 0, flashModeCode(), sizeFreqCode()))
        out.write(le32(elf.entry))
        // Extended header: WP pin, drive strengths, chip id, min rev, min/max full rev, reserved, hash appended.
        out.write(byteArrayOf(0xEE.toByte(), 0, 0, 0))
        out.write(le16(target.chipId))
        out.write(byteArrayOf(0))
        out.write(le16(0))
        out.write(le16(0xFFFF))
        out.write(byteArrayOf(0, 0, 0, 0, 1))

        val dataRanges = ArrayList<IntRange>() // where segment payloads live in the output, for checksum + SHA patch
        var count = 0
        fun writeSegment(seg: Segment) {
            val padded = pad4(seg.data)
            out.write(le32(seg.address))
            out.write(le32(padded.size.toLong()))
            dataRanges += out.size until out.size + padded.size
            out.write(padded)
            count++
        }

        while (flash.isNotEmpty()) {
            val segment = flash.first()
            val padLength = alignmentNeeded(segment, out.size)
            if (padLength > 0) {
                if (ram.isNotEmpty() && padLength > SEG_HEADER) {
                    val head = ram.first()
                    val piece = Segment(head.address, head.data.copyOfRange(0, minOf(padLength, head.data.size)))
                    head.address += piece.data.size
                    head.data = head.data.copyOfRange(piece.data.size, head.data.size)
                    if (head.data.isEmpty()) ram.removeAt(0)
                    writeSegment(piece)
                } else {
                    writeSegment(Segment(0, ByteArray(padLength)))
                }
            } else {
                check((out.size + SEG_HEADER) % IROM_ALIGN == (segment.address % IROM_ALIGN).toInt()) { "flash segment misaligned" }
                // esptool: bootloader didn't map the last MMU page when a segment ended < 0x24 bytes past it.
                val end = out.size + segment.data.size + SEG_HEADER
                val remainder = end % IROM_ALIGN
                if (remainder < 0x24) segment.data = segment.data + ByteArray(0x24 - remainder)
                writeSegment(segment)
                flash.removeAt(0)
            }
        }
        ram.forEach(::writeSegment)

        val image = out.toByteArray()
        image[1] = count.toByte()
        if (elfShaOffset != null) {
            val digest = sha256(elfBytes)
            val range = dataRanges.firstOrNull { elfShaOffset in it && elfShaOffset + digest.size - 1 in it }
                ?: throw IllegalStateException("ELF SHA-256 offset 0x${elfShaOffset.toString(16)} is not inside a segment")
            digest.copyInto(image, elfShaOffset)
            check(range.first <= elfShaOffset)
        }

        var checksum = CHECKSUM_SEED
        for (range in dataRanges) for (i in range) checksum = checksum xor (image[i].toInt() and 0xFF)
        val withChecksum = Buffer()
        withChecksum.write(image)
        val align = 15 - (image.size % 16)
        withChecksum.write(ByteArray(align))
        withChecksum.write(byteArrayOf(checksum.toByte()))
        val body = withChecksum.toByteArray()
        return body + sha256(body)
    }

    private fun isFlash(address: Long) = target.flashRanges.any { address in it }

    private fun mergeAdjacent(segments: List<Segment>): List<Segment> {
        val sorted = segments.sortedBy { it.address }
        val out = ArrayList<Segment>()
        for (seg in sorted) {
            val prev = out.lastOrNull()
            if (prev != null && prev.address + prev.data.size == seg.address && isFlash(prev.address) == isFlash(seg.address)) {
                prev.data = prev.data + seg.data
            } else {
                out += Segment(seg.address, seg.data)
            }
        }
        return out
    }

    /** esptool `get_alignment_data_needed`. */
    private fun alignmentNeeded(segment: Segment, position: Int): Int {
        val alignPast = (segment.address % IROM_ALIGN).toInt() - SEG_HEADER
        var padLength = (IROM_ALIGN - (position % IROM_ALIGN)) + alignPast
        if (padLength == 0 || padLength == IROM_ALIGN) return 0
        padLength -= SEG_HEADER
        if (padLength < 0) padLength += IROM_ALIGN
        return padLength
    }

    private fun flashModeCode(): Byte = when (target.flashMode) {
        "qio" -> 0
        "qout" -> 1
        "dio" -> 2
        "dout" -> 3
        else -> throw IllegalArgumentException("flash mode ${target.flashMode}")
    }.toByte()

    private fun sizeFreqCode(): Byte {
        val size = when (target.flashSize) {
            "1MB" -> 0x00; "2MB" -> 0x10; "4MB" -> 0x20; "8MB" -> 0x30; "16MB" -> 0x40; "32MB" -> 0x50
            else -> throw IllegalArgumentException("flash size ${target.flashSize}")
        }
        val freq = when (target.flashFreq) {
            "40m" -> 0x0; "26m" -> 0x1; "20m" -> 0x2; "80m" -> 0xF
            else -> throw IllegalArgumentException("flash freq ${target.flashFreq}")
        }
        return (size or freq).toByte()
    }

    private class Buffer {
        private var bytes = ByteArray(64 * 1024)
        var size = 0
            private set

        fun write(chunk: ByteArray) {
            if (size + chunk.size > bytes.size) bytes = bytes.copyOf(maxOf(bytes.size * 2, size + chunk.size))
            chunk.copyInto(bytes, size)
            size += chunk.size
        }

        fun toByteArray(): ByteArray = bytes.copyOf(size)
    }

    companion object {
        private const val MAGIC = 0xE9
        private const val CHECKSUM_SEED = 0xEF
        private const val IROM_ALIGN = 0x10000
        private const val SEG_HEADER = 8

        private fun pad4(data: ByteArray): ByteArray =
            if (data.size % 4 == 0) data else data + ByteArray(4 - data.size % 4)

        internal fun le32(value: Long): ByteArray = byteArrayOf(
            value.toByte(), (value ushr 8).toByte(), (value ushr 16).toByte(), (value ushr 24).toByte(),
        )

        private fun le16(value: Int): ByteArray = byteArrayOf(value.toByte(), (value ushr 8).toByte())
    }
}

/**
 * Port of ESP-IDF `gen_esp32part.py` (binary output): converts a partitions CSV into the 0xC00-byte table
 * flashed at 0x8000. Each entry is 32 bytes (`0xAA50`, type, subtype, offset, size, 16-byte label, flags),
 * followed by an MD5 entry (`0xEBEB` + 14×0xFF + digest) and 0xFF fill.
 */
object PartitionTable {

    data class Entry(val name: String, val type: Int, val subtype: Int, val offset: Int, val size: Int, val flags: Int = 0)

    private val types = mapOf("app" to 0x00, "data" to 0x01)
    private val subtypes = mapOf(
        "factory" to 0x00, "test" to 0x20, "ota" to 0x00, "phy" to 0x01, "nvs" to 0x02, "coredump" to 0x03,
        "nvs_keys" to 0x04, "efuse" to 0x05, "undefined" to 0x06, "esphttpd" to 0x80, "fat" to 0x81,
        "spiffs" to 0x82, "littlefs" to 0x83,
    )

    fun parse(csv: String): List<Entry> {
        val entries = ArrayList<Entry>()
        var nextOffset = 0x9000
        csv.lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val cols = line.split(',').map { it.trim() }
            require(cols.size >= 5) { "bad partition line: $line" }
            val type = types[cols[1]] ?: parseNumber(cols[1])
            val subtype = when {
                type == 0x00 && cols[2].startsWith("ota_") -> 0x10 + cols[2].removePrefix("ota_").toInt()
                else -> subtypes[cols[2]] ?: parseNumber(cols[2])
            }
            val align = if (type == 0x00) 0x10000 else 0x1000
            val offset = if (cols[3].isEmpty()) ((nextOffset + align - 1) / align) * align else parseNumber(cols[3])
            val size = parseNumber(cols[4])
            val flags = if (cols.getOrNull(5)?.contains("encrypted") == true) 1 else 0
            entries += Entry(cols[0], type, subtype, offset, size, flags)
            nextOffset = offset + size
        }
        return entries
    }

    fun toBinary(entries: List<Entry>, md5: (ByteArray) -> ByteArray): ByteArray {
        val table = ArrayList<Byte>()
        for (e in entries) {
            val row = ByteArray(32)
            row[0] = 0xAA.toByte(); row[1] = 0x50
            row[2] = e.type.toByte(); row[3] = e.subtype.toByte()
            EspImageBuilder.le32(e.offset.toLong()).copyInto(row, 4)
            EspImageBuilder.le32(e.size.toLong()).copyInto(row, 8)
            e.name.encodeToByteArray().take(16).toByteArray().copyInto(row, 12)
            EspImageBuilder.le32(e.flags.toLong()).copyInto(row, 28)
            table += row.toList()
        }
        val body = table.toByteArray()
        val md5Row = ByteArray(32) { 0xFF.toByte() }
        md5Row[0] = 0xEB.toByte(); md5Row[1] = 0xEB.toByte()
        md5(body).copyInto(md5Row, 16)
        val out = ByteArray(0xC00) { 0xFF.toByte() }
        (body + md5Row).copyInto(out)
        return out
    }

    /** Offset and size of the first app partition (where the sketch goes). */
    fun firstApp(entries: List<Entry>): Entry? = entries.firstOrNull { it.type == 0x00 }

    private fun parseNumber(raw: String): Int {
        val s = raw.trim().uppercase()
        return when {
            s.startsWith("0X") -> s.substring(2).toLong(16).toInt()
            s.endsWith("K") -> s.dropLast(1).toInt() * 1024
            s.endsWith("M") -> s.dropLast(1).toInt() * 1024 * 1024
            else -> s.toInt()
        }
    }
}
