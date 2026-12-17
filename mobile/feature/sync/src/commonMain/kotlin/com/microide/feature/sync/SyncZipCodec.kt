package com.microide.feature.sync

/**
 * Pure-Kotlin multiplatform STORED ZIP encoder/decoder for multi-file Cloud Project Sync (P2-01).
 *
 * Encodes a project's full relative directory tree (`src/main.ino`, `src/drivers/pins.h`, `microide.json`, …)
 * into a standard PKZIP 2.0 archive with IEEE 802.3 CRC-32, and safely decodes archives while blocking
 * path traversal (`..`, absolute paths, backslashes).
 */
object SyncZipCodec {

    private val crcTable: IntArray = IntArray(256) { i ->
        var c = i
        repeat(8) {
            c = if ((c and 1) != 0) (c ushr 1) xor 0xEDB88320.toInt() else (c ushr 1)
        }
        c
    }

    fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 'P'.code.toByte() &&
            bytes[1] == 'K'.code.toByte() &&
            bytes[2] == 3.toByte() &&
            bytes[3] == 4.toByte()

    fun encode(files: Map<String, String>): ByteArray {
        require(files.isNotEmpty()) { "Project files map must not be empty" }
        val items = files.entries.sortedBy { it.key }.map { (rawPath, text) ->
            val path = sanitizePath(rawPath)
            val nameBytes = path.encodeToByteArray()
            val dataBytes = text.encodeToByteArray()
            Item(nameBytes, dataBytes, crc32(dataBytes))
        }

        var localSize = 0
        var centralSize = 0
        for (it in items) {
            localSize += 30 + it.name.size + it.data.size
            centralSize += 46 + it.name.size
        }
        val out = ByteArray(localSize + centralSize + 22)
        var pos = 0
        val offsets = IntArray(items.size)

        items.forEachIndexed { idx, it ->
            offsets[idx] = pos
            pos = putInt32(out, pos, 0x04034B50)
            pos = putInt16(out, pos, 20)
            pos = putInt16(out, pos, 0x0800)
            pos = putInt16(out, pos, 0)
            pos = putInt16(out, pos, 0)
            pos = putInt16(out, pos, 0)
            pos = putInt32(out, pos, it.crc)
            pos = putInt32(out, pos, it.data.size)
            pos = putInt32(out, pos, it.data.size)
            pos = putInt16(out, pos, it.name.size)
            pos = putInt16(out, pos, 0)
            it.name.copyInto(out, pos)
            pos += it.name.size
            it.data.copyInto(out, pos)
            pos += it.data.size
        }

        val centralStart = pos
        items.forEachIndexed { idx, it ->
            pos = putInt32(out, pos, 0x02014B50)
            pos = putInt16(out, pos, 20)
            pos = putInt16(out, pos, 20)
            pos = putInt16(out, pos, 0x0800)
            pos = putInt16(out, pos, 0)
            pos = putInt16(out, pos, 0)
            pos = putInt16(out, pos, 0)
            pos = putInt32(out, pos, it.crc)
            pos = putInt32(out, pos, it.data.size)
            pos = putInt32(out, pos, it.data.size)
            pos = putInt16(out, pos, it.name.size)
            pos = putInt16(out, pos, 0)
            pos = putInt16(out, pos, 0)
            pos = putInt16(out, pos, 0)
            pos = putInt16(out, pos, 0)
            pos = putInt32(out, pos, 0)
            pos = putInt32(out, pos, offsets[idx])
            it.name.copyInto(out, pos)
            pos += it.name.size
        }

        val centralLen = pos - centralStart
        pos = putInt32(out, pos, 0x06054B50)
        pos = putInt16(out, pos, 0)
        pos = putInt16(out, pos, 0)
        pos = putInt16(out, pos, items.size)
        pos = putInt16(out, pos, items.size)
        pos = putInt32(out, pos, centralLen)
        pos = putInt32(out, pos, centralStart)
        putInt16(out, pos, 0)
        return out
    }

    /** Decodes a STORED ZIP archive into a relative-path -> UTF-8 content map, verifying CRC-32 & paths. */
    fun decode(bytes: ByteArray): Map<String, String> {
        val out = linkedMapOf<String, String>()
        var pos = 0
        while (pos + 30 <= bytes.size && getInt32(bytes, pos) == 0x04034B50) {
            val method = getInt16(bytes, pos + 8)
            require(method == 0) { "Unsupported ZIP compression method: $method (expected STORED=0)" }
            val expectedCrc = getInt32(bytes, pos + 14)
            val compSize = getInt32(bytes, pos + 18)
            val uncompSize = getInt32(bytes, pos + 22)
            require(compSize == uncompSize && compSize >= 0) { "Corrupt STORED ZIP entry size" }
            val nameLen = getInt16(bytes, pos + 26)
            val extraLen = getInt16(bytes, pos + 28)
            val nameStart = pos + 30
            val dataStart = nameStart + nameLen + extraLen
            val dataEnd = dataStart + compSize
            require(dataEnd <= bytes.size) { "Truncated ZIP entry" }

            val rawName = bytes.copyOfRange(nameStart, nameStart + nameLen).decodeToString()
            if (!rawName.endsWith("/")) {
                val safePath = sanitizePath(rawName)
                val data = bytes.copyOfRange(dataStart, dataEnd)
                require(crc32(data) == expectedCrc) { "CRC-32 mismatch for $safePath" }
                require(!out.containsKey(safePath)) { "Duplicate ZIP path: $safePath" }
                out[safePath] = data.decodeToString()
            }
            pos = dataEnd
        }
        return out
    }

    private fun sanitizePath(raw: String): String {
        val clean = raw.replace('\\', '/').trimStart('/')
        require(clean.isNotEmpty() && !clean.split('/').any { it == ".." || it == "." || it.isEmpty() }) {
            "Unsafe project archive path: $raw"
        }
        return clean
    }

    private fun crc32(bytes: ByteArray): Int {
        var crc = 0xFFFFFFFF.toInt()
        for (b in bytes) {
            crc = (crc ushr 8) xor crcTable[(crc xor (b.toInt() and 0xFF)) and 0xFF]
        }
        return crc xor 0xFFFFFFFF.toInt()
    }

    private fun putInt16(buf: ByteArray, off: Int, v: Int): Int {
        buf[off] = (v and 0xFF).toByte()
        buf[off + 1] = ((v ushr 8) and 0xFF).toByte()
        return off + 2
    }

    private fun putInt32(buf: ByteArray, off: Int, v: Int): Int {
        buf[off] = (v and 0xFF).toByte()
        buf[off + 1] = ((v ushr 8) and 0xFF).toByte()
        buf[off + 2] = ((v ushr 16) and 0xFF).toByte()
        buf[off + 3] = ((v ushr 24) and 0xFF).toByte()
        return off + 4
    }

    private fun getInt16(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or ((buf[off + 1].toInt() and 0xFF) shl 8)

    private fun getInt32(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or
            ((buf[off + 1].toInt() and 0xFF) shl 8) or
            ((buf[off + 2].toInt() and 0xFF) shl 16) or
            ((buf[off + 3].toInt() and 0xFF) shl 24)

    private class Item(val name: ByteArray, val data: ByteArray, val crc: Int)
}
