package com.microide.feature.build.api

/**
 * Pure-Kotlin multiplatform (Android + iOS `commonMain`) STORED ZIP archive writer with IEEE 802.3 CRC-32
 * and pure-Kotlin SHA-256 hex digest helper (P0-01 / P1-13).
 *
 * Produces standard PKZIP 2.0 archives accepted by `java.util.zip.ZipInputStream` on the backend without
 * requiring platform-specific compression APIs.
 */
object WorkspaceZipPacker {

    private val crcTable: IntArray = IntArray(256) { i ->
        var c = i
        repeat(8) {
            c = if ((c and 1) != 0) (c ushr 1) xor 0xEDB88320.toInt() else (c ushr 1)
        }
        c
    }

    /** Packs [files] (relative path -> UTF-8 source text) into a standard ZIP byte array. */
    fun pack(files: Map<String, String>): ByteArray {
        require(files.isNotEmpty()) { "Workspace contains no source files to build" }
        val entries = files.entries.sortedBy { it.key }.map { (rawPath, content) ->
            val cleanPath = sanitizePath(rawPath)
            val nameBytes = cleanPath.encodeToByteArray()
            val dataBytes = content.encodeToByteArray()
            ZipItem(nameBytes, dataBytes, crc32(dataBytes))
        }

        // Compute exact output size up front to avoid reallocations
        var localSize = 0
        var centralSize = 0
        for (item in entries) {
            localSize += 30 + item.name.size + item.data.size
            centralSize += 46 + item.name.size
        }
        val out = ByteArray(localSize + centralSize + 22)
        var pos = 0

        val offsets = IntArray(entries.size)
        entries.forEachIndexed { idx, item ->
            offsets[idx] = pos
            pos = writeInt32LE(out, pos, 0x04034B50) // Local file header signature
            pos = writeInt16LE(out, pos, 20)         // Version needed (2.0)
            pos = writeInt16LE(out, pos, 0x0800)     // UTF-8 filename flag
            pos = writeInt16LE(out, pos, 0)          // Compression method: STORED
            pos = writeInt16LE(out, pos, 0)          // Mod time
            pos = writeInt16LE(out, pos, 0)          // Mod date
            pos = writeInt32LE(out, pos, item.crc)
            pos = writeInt32LE(out, pos, item.data.size)
            pos = writeInt32LE(out, pos, item.data.size)
            pos = writeInt16LE(out, pos, item.name.size)
            pos = writeInt16LE(out, pos, 0)          // Extra field length
            item.name.copyInto(out, pos)
            pos += item.name.size
            item.data.copyInto(out, pos)
            pos += item.data.size
        }

        val centralStart = pos
        entries.forEachIndexed { idx, item ->
            pos = writeInt32LE(out, pos, 0x02014B50) // Central directory header signature
            pos = writeInt16LE(out, pos, 20)         // Version made by
            pos = writeInt16LE(out, pos, 20)         // Version needed
            pos = writeInt16LE(out, pos, 0x0800)     // UTF-8 flag
            pos = writeInt16LE(out, pos, 0)          // Method: STORED
            pos = writeInt16LE(out, pos, 0)          // Mod time
            pos = writeInt16LE(out, pos, 0)          // Mod date
            pos = writeInt32LE(out, pos, item.crc)
            pos = writeInt32LE(out, pos, item.data.size)
            pos = writeInt32LE(out, pos, item.data.size)
            pos = writeInt16LE(out, pos, item.name.size)
            pos = writeInt16LE(out, pos, 0)          // Extra length
            pos = writeInt16LE(out, pos, 0)          // Comment length
            pos = writeInt16LE(out, pos, 0)          // Disk start
            pos = writeInt16LE(out, pos, 0)          // Internal attrs
            pos = writeInt32LE(out, pos, 0)          // External attrs
            pos = writeInt32LE(out, pos, offsets[idx])
            item.name.copyInto(out, pos)
            pos += item.name.size
        }

        val centralLength = pos - centralStart
        pos = writeInt32LE(out, pos, 0x06054B50) // EOCD signature
        pos = writeInt16LE(out, pos, 0)          // Disk number
        pos = writeInt16LE(out, pos, 0)          // Central dir disk
        pos = writeInt16LE(out, pos, entries.size)
        pos = writeInt16LE(out, pos, entries.size)
        pos = writeInt32LE(out, pos, centralLength)
        pos = writeInt32LE(out, pos, centralStart)
        writeInt16LE(out, pos, 0)                // ZIP comment length
        return out
    }

    internal fun crc32(bytes: ByteArray): Int {
        var crc = 0xFFFFFFFF.toInt()
        for (b in bytes) {
            val idx = (crc xor (b.toInt() and 0xFF)) and 0xFF
            crc = (crc ushr 8) xor crcTable[idx]
        }
        return crc xor 0xFFFFFFFF.toInt()
    }

    private fun sanitizePath(raw: String): String {
        val clean = raw.replace('\\', '/').trimStart('/')
        require(clean.isNotEmpty() && !clean.split('/').any { it == ".." || it == "." || it.isEmpty() }) {
            "Unsafe workspace file path: $raw"
        }
        return clean
    }

    private fun writeInt16LE(buf: ByteArray, offset: Int, v: Int): Int {
        buf[offset] = (v and 0xFF).toByte()
        buf[offset + 1] = ((v ushr 8) and 0xFF).toByte()
        return offset + 2
    }

    private fun writeInt32LE(buf: ByteArray, offset: Int, v: Int): Int {
        buf[offset] = (v and 0xFF).toByte()
        buf[offset + 1] = ((v ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((v ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((v ushr 24) and 0xFF).toByte()
        return offset + 4
    }

    private class ZipItem(val name: ByteArray, val data: ByteArray, val crc: Int)
}

/** Pure-Kotlin FIPS 180-4 SHA-256 hex digest for multiplatform artifact integrity verification (P1-13). */
internal object Sha256Digest {
    private val K = intArrayOf(
        0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(), 0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
        0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
        0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(), 0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
        0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(), 0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(), 0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt(),
    )

    fun hex(input: ByteArray): String {
        val bitLen = input.size.toLong() * 8L
        val padLen = ((56 - (input.size + 1) % 64) + 64) % 64
        val padded = ByteArray(input.size + 1 + padLen + 8)
        input.copyInto(padded)
        padded[input.size] = 0x80.toByte()
        for (i in 0 until 8) {
            padded[padded.size - 1 - i] = ((bitLen ushr (i * 8)) and 0xFF).toByte()
        }

        var h0 = 0x6a09e667
        var h1 = 0xbb67ae85.toInt()
        var h2 = 0x3c6ef372
        var h3 = 0xa54ff53a.toInt()
        var h4 = 0x510e527f
        var h5 = 0x9b05688c.toInt()
        var h6 = 0x1f83d9ab
        var h7 = 0x5be0cd19

        val w = IntArray(64)
        var off = 0
        while (off < padded.size) {
            for (i in 0 until 16) {
                val j = off + i * 4
                w[i] = ((padded[j].toInt() and 0xFF) shl 24) or
                    ((padded[j + 1].toInt() and 0xFF) shl 16) or
                    ((padded[j + 2].toInt() and 0xFF) shl 8) or
                    (padded[j + 3].toInt() and 0xFF)
            }
            for (i in 16 until 64) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }

            var a = h0
            var b = h1
            var c = h2
            var d = h3
            var e = h4
            var f = h5
            var g = h6
            var h = h7

            for (i in 0 until 64) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val temp1 = h + s1 + ch + K[i] + w[i]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val temp2 = s0 + maj

                h = g
                g = f
                f = e
                e = d + temp1
                d = c
                c = b
                b = a
                a = temp1 + temp2
            }

            h0 += a
            h1 += b
            h2 += c
            h3 += d
            h4 += e
            h5 += f
            h6 += g
            h7 += h
            off += 64
        }

        val hexChars = "0123456789abcdef"
        val sb = StringBuilder(64)
        for (word in intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)) {
            for (shift in 28 downTo 0 step 4) {
                sb.append(hexChars[(word ushr shift) and 0xF])
            }
        }
        return sb.toString()
    }
}
